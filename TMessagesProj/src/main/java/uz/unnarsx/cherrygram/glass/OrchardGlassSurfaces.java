/* Orchard Messenger experimental graphics code. GPL-3.0-or-later. */
package uz.unnarsx.cherrygram.glass;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.TextureView;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import androidx.annotation.RequiresApi;
import org.telegram.ui.MainTabsLayout;
import org.telegram.ui.Components.chat.ViewPositionWatcher;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * One full-page, GPU-only backdrop shared by bounded, individually refracting chrome surfaces.
 * Source must be a sibling below all registered foreground controls; never capture the root.
 * The caller owns the real interactive Views and their fallback Drawables.
 */
@RequiresApi(29)
public final class OrchardGlassSurfaces {
    public interface Status { void update(String text); }
    public static final class Target {
        final View view;
        final float corner;
        final int inset;
        final Drawable fallback;
        final View[] segments;
        final Drawable[] segmentFallbacks;
        float press;
        boolean replaced;
        public Target(View view,float corner,int inset) {
            this.view=view;this.corner=Math.max(.12f,Math.min(1f,corner));this.inset=Math.max(0,inset);
            fallback=view.getBackground();segments=null;segmentFallbacks=null;
        }
        /** Three equally high, horizontally arranged interactive controls. */
        public Target(View container,View left,View middle,View right){
            view=container;corner=1f;inset=0;fallback=null;
            segments=new View[]{left,middle,right};segmentFallbacks=new Drawable[]{left.getBackground(),middle.getBackground(),right.getBackground()};
        }
        private void replace(Drawable drawable,View control,boolean value){
            if(drawable instanceof BlurredBackgroundDrawable)
                ((BlurredBackgroundDrawable)drawable).setOrchardLiveReplacement(value);
            else if(drawable!=null)drawable.setAlpha(value?0:255);
            control.invalidate();
        }
        void live(boolean value) {
            if(replaced==value)return;
            replaced=value;
            if(segments!=null){
                for(int i=0;i<segments.length;i++)replace(segmentFallbacks[i],segments[i],value);
            }else replace(fallback,view,value);
        }
    }
    private static OrchardGlassSurfaces owner;
    private static WeakReference<OrchardGlassSurfaces> waiting=new WeakReference<>(null);
    private final FrameLayout root;
    private final OrchardLiveTabs.CaptureSource source;
    private final Status status;
    private final LegacyGlassSession.Material material;
    private final ArrayList<Target> targets=new ArrayList<>(),visible=new ArrayList<>();
    private final RectF page=new RectF(),bounds=new RectF(),selection=new RectF(),captureBounds=new RectF();
    private final RectF compoundA=new RectF(),compoundB=new RectF(),compoundC=new RectF();
    private final int[] location=new int[2];
    private final Runnable updateTask=()->{posted=false;update();};
    private final ViewTreeObserver.OnPreDrawListener preDraw=()->{schedule();return true;};
    private TextureView texture;
    private LegacyGlassSession session;
    private LegacyGlassSession.Region[] last=new LegacyGlassSession.Region[0];
    private int width,height,revision,lastRevision=Integer.MIN_VALUE;
    private boolean active,posted,retiring,failed;
    private Target pressed;
    private ValueAnimator pressAnimation;
    private String lastStatus="";
    public OrchardGlassSurfaces(FrameLayout root,OrchardLiveTabs.CaptureSource source,Status status) {
        this.root=root;this.source=source;this.status=status;
        material=OrchardGlassOptions.material(root.getContext());
    }
    public void setTargets(List<Target> value) {
        // Identical targets (e.g. tab switching) need no fallback reset or pipeline restart.
        if(targets.equals(value))return;
        // Restore old chrome before dropping references; all targets are main-thread owned.
        for(Target t:targets)t.live(false);
        targets.clear();targets.addAll(value);
        last=new LegacyGlassSession.Region[0];lastRevision=Integer.MIN_VALUE;
        if(texture!=null)texture.setAlpha(.001f);
        schedule();
    }
    public void start() {
        if(active)return;
        active=true;root.getViewTreeObserver().addOnPreDrawListener(preDraw);
        report("Ultra Max · preparing");schedule();
    }
    public void stop() {
        active=false;root.removeCallbacks(updateTask);posted=false;
        if(root.getViewTreeObserver().isAlive())root.getViewTreeObserver().removeOnPreDrawListener(preDraw);
        if(pressAnimation!=null){pressAnimation.cancel();pressAnimation=null;}
        if(pressed!=null){pressed.press=0;pressed=null;}
        detach();
    }
    private void report(String text) {
        if(!text.equals(lastStatus)){lastStatus=text;if(status!=null)status.update(text);}
    }
    private void schedule() {if(active&&!posted){posted=true;root.post(updateTask);}}
    private void releaseLease() {
        if(owner!=this)return;
        owner=null;OrchardGlassSurfaces next=waiting.get();waiting.clear();if(next!=null)next.schedule();
    }
    private boolean validPage() {
        View p=source.view();
        return active&&root.isAttachedToWindow()&&root.isShown()&&p!=null&&p.getParent()==root&&p.isShown()
            &&ViewPositionWatcher.computeRectInParent(p,root,page)&&p.getWidth()>2&&p.getHeight()>2;
    }
    private LegacyGlassSession.Region[] collect() {
        visible.clear();ArrayList<LegacyGlassSession.Region> values=new ArrayList<>();
        for(Target t:targets) {
            View v=t.view;
            if(values.size()>=12||!v.isShown()||v.getAlpha()<.999f||
                Math.abs(v.getScaleX()-1f)>.001f||Math.abs(v.getScaleY()-1f)>.001f||
                !ViewPositionWatcher.computeRectInParent(v,root,bounds)) {t.live(false);continue;}
            float compoundLeft=0,compoundRight=0,compoundGap=0;
            if(t.segments!=null){
                if(!ViewPositionWatcher.computeRectInParent(t.segments[0],root,compoundA)||
                    !ViewPositionWatcher.computeRectInParent(t.segments[1],root,compoundB)||
                    !ViewPositionWatcher.computeRectInParent(t.segments[2],root,compoundC)){
                    t.live(false);continue;
                }
                float total=compoundC.right-compoundA.left,gap1=compoundB.left-compoundA.right,gap2=compoundC.left-compoundB.right;
                if(!GlassSurfaceGeometry.validCompound(total,compoundA.width(),compoundB.width(),compoundC.width(),gap1,gap2)||Math.abs(compoundA.top-compoundB.top)>2||
                    Math.abs(compoundC.top-compoundB.top)>2||Math.abs(compoundA.bottom-compoundB.bottom)>2||
                    Math.abs(compoundC.bottom-compoundB.bottom)>2){t.live(false);continue;}
                bounds.set(compoundA);bounds.union(compoundB);bounds.union(compoundC);
                compoundLeft=compoundA.width()/total;compoundRight=compoundC.width()/total;
                compoundGap=(gap1+gap2)*.5f/total;
            }
            bounds.inset(t.inset,t.inset);bounds.offset(-page.left,-page.top);
            int l=Math.round(bounds.left),top=Math.round(bounds.top),w=Math.round(bounds.width()),h=Math.round(bounds.height());
            if(!GlassSurfaceGeometry.fits(l,top,w,h,width,height)){t.live(false);continue;}
            float center=.5f,sw=0f;
            if(v instanceof MainTabsLayout){
                ((MainTabsLayout)v).getOrchardSelectedBounds(selection);
                if(!selection.isEmpty()){center=Math.max(0,Math.min(1,(selection.centerX()-t.inset)/w));sw=Math.min(1,selection.width()/w);}
            }
            visible.add(t);values.add(new LegacyGlassSession.Region(l,top,w,h,t.corner,center,sw,t.press,compoundLeft,compoundRight,compoundGap));
        }
        return values.toArray(new LegacyGlassSession.Region[0]);
    }
    private boolean same(LegacyGlassSession.Region[] a,LegacyGlassSession.Region[] b) {
        if(a.length!=b.length)return false;
        for(int i=0;i<a.length;i++)if(!a[i].same(b[i]))return false;
        return true;
    }
    private boolean sameGeometry(LegacyGlassSession.Region[] a,LegacyGlassSession.Region[] b) {
        if(a.length!=b.length)return false;
        for(int i=0;i<a.length;i++)if(a[i].left!=b[i].left||a[i].top!=b[i].top||a[i].width!=b[i].width||a[i].height!=b[i].height)return false;
        return true;
    }
    private void update() {
        if(!validPage()){detach();return;}
        if(failed||retiring)return;
        int w=source.view().getWidth(),h=source.view().getHeight();
        if(texture!=null&&(w!=width||h!=height)){detach();schedule();return;}
        width=w;height=h;
        LegacyGlassSession.Region[] now=collect();
        if(now.length==0){detach();return;}
        if(texture==null){
            if(owner!=null&&owner!=this){waiting=new WeakReference<>(this);return;}
            owner=this;last=now;attach();return;
        }
        texture.setX(page.left);texture.setY(page.top);
        boolean changed=!same(now,last);
        if(changed&&!sameGeometry(now,last)){
            for(Target t:targets)t.live(false);
            texture.setAlpha(.001f);
        }
        last=now;
        int r=source.revision();
        if(session!=null&&(changed||r!=lastRevision)){
            lastRevision=r;session.setRegions(now);session.request(++revision);
        }
    }
    private void attach() {
        final TextureView target=new TextureView(root.getContext());
        texture=target;target.setOpaque(false);target.setClickable(false);target.setFocusable(false);
        target.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        target.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            private LegacyGlassSession owned;
            @Override public void onSurfaceTextureAvailable(SurfaceTexture surface,int tw,int th){
                if(!active||texture!=target)return;
                owned=new LegacyGlassSession(surface,tw,th,++revision,true,message->{
                    if(message.startsWith("Glass unavailable"))root.post(()->{
                        if(texture==target){
                            failed=!message.contains("Live source no longer eligible");
                            report(failed?"Ultra Max · fallback":"Ultra Max · preparing");
                            detach();schedule();
                        }
                    });
                },new LegacyGlassSession.LiveSource(){
                    @Override public boolean capture(Canvas canvas,int cw,int ch){
                        if(texture!=target||!validPage()||source.view().getWidth()!=width||source.view().getHeight()!=height)return false;
                        int save=canvas.save();
                        try{canvas.scale(cw/(float)width,ch/(float)height);captureBounds.set(0,0,width,height);return source.capture(canvas,captureBounds);}
                        finally{canvas.restoreToCount(save);}
                    }
                    @Override public void released(){retiring=false;releaseLease();schedule();}
                },true);
                session=owned;lastRevision=source.revision();owned.setRegions(last);owned.setMaterial(material);owned.start();
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s,int w,int h){
                if(owned!=null&&(w!=width||h!=height))root.post(()->{if(texture==target){detach();schedule();}});
            }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s){
                for(Target t:targets)t.live(false);
                if(owned==null){releaseLease();return true;}
                if(session==owned)session=null;
                retiring=true;owned.closeAndReleaseOutput();owned=null;return false;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture s){
                if(active&&texture==target&&!failed){
                    target.setAlpha(1f);
                    for(Target t:visible)t.live(true);
                    report("Ultra Max · "+visible.size()+" live");
                }
            }
        });
        root.addView(target,root.indexOfChild(source.view())+1,new FrameLayout.LayoutParams(width,height,Gravity.TOP|Gravity.LEFT));
        target.setX(page.left);target.setY(page.top);
        target.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(texture==target){target.setX(page.left);target.setY(page.top);}});
    }
    private void detach(){
        for(Target t:targets)t.live(false);
        TextureView old=texture;texture=null;
        LegacyGlassSession oldSession=session;session=null;
        if(oldSession!=null){retiring=true;oldSession.close();}
        if(old!=null)root.removeView(old);
        lastRevision=Integer.MIN_VALUE;
        if(!retiring)releaseLease();
    }
    /** Optical feedback only; never consumes an event or changes a native control's hit target. */
    public void onTouch(MotionEvent event) {
        if(!active)return;
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            if(pressAnimation!=null){pressAnimation.cancel();pressAnimation=null;}
            if(pressed!=null)pressed.press=0;
            pressed=null;
            for(int i=visible.size()-1;i>=0;i--){
                Target t=visible.get(i);t.view.getLocationOnScreen(location);
                float x=event.getRawX()-location[0],y=event.getRawY()-location[1];
                if(x>=0&&y>=0&&x<t.view.getWidth()&&y<t.view.getHeight()){
                    pressed=t;t.press=1;break;
                }
            }
            schedule();
        }else if((action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)&&pressed!=null){
            final Target t=pressed;pressed=null;
            pressAnimation=ValueAnimator.ofFloat(t.press,0f);
            pressAnimation.setDuration(240);
            pressAnimation.setInterpolator(new android.view.animation.DecelerateInterpolator(1.7f));
            pressAnimation.addUpdateListener(a->{t.press=(float)a.getAnimatedValue();schedule();});
            pressAnimation.start();
        }
    }
}
