/* Orchard Messenger experimental graphics code. GPL-3.0-or-later. */
package uz.unnarsx.cherrygram.glass;

import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.view.Gravity;
import android.view.TextureView;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import androidx.annotation.RequiresApi;
import java.lang.ref.WeakReference;
import org.telegram.ui.DialogsActivity;
import org.telegram.ui.MainTabsLayout;
import org.telegram.ui.Components.chat.ViewPositionWatcher;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;

/** First production-surface experiment; one bounded session, original controls remain untouched. */
@RequiresApi(29)
public final class OrchardLiveTabs {
    public interface Source { DialogsActivity get(); }
    /** The offline fixture and the real DialogsActivity share the same rendering/session code. */
    public interface CaptureSource {
        View view();
        int revision();
        boolean capture(Canvas canvas, RectF region);
    }
    private static java.util.function.Supplier<CaptureSource> adapt(Source source) {
        return new java.util.function.Supplier<CaptureSource>() {
            private DialogsActivity previous;
            private CaptureSource adapter;
            @Override public CaptureSource get() {
                DialogsActivity current=source.get();
                if(current!=previous) {
                    previous=current;
                    adapter=current==null?null:new CaptureSource() {
                        @Override public View view(){return current.getFragmentView();}
                        @Override public int revision(){return current.getOrchardGlassRevision();}
                        @Override public boolean capture(Canvas canvas,RectF region){return current.captureOrchardGlass(canvas,region);}
                    };
                }
                return adapter;
            }
        };
    }
    public static OrchardLiveTabs forOffline(FrameLayout root, FrameLayout wrapper, MainTabsLayout tabs,
            BlurredBackgroundDrawable fallback,int inset,java.util.function.Supplier<CaptureSource> source) {
        return new OrchardLiveTabs(root,wrapper,tabs,fallback,inset,source);
    }
    private final FrameLayout root,wrapper;
    private final MainTabsLayout tabs;
    private final BlurredBackgroundDrawable fallback;
    private final int inset;
    private final java.util.function.Supplier<CaptureSource> source;
    private final RectF local=new RectF(),region=new RectF(),pageRect=new RectF(),selected=new RectF();
    private final LegacyGlassSession.Material material;
    private TextureView texture;
    private LegacyGlassSession session;
    private CaptureSource page;
    private int revision,lastPageRevision;
    private float lastX,lastY,lastCenter,lastWidth;
    private int width,height;
    private boolean active,posted,retiring,failed;
    // Main-thread lease: no overlapping live HWUI/EGL sessions even across fragment recreation.
    private static OrchardLiveTabs owner;
    private static WeakReference<OrchardLiveTabs> waiting=new WeakReference<>(null);
    private final ViewTreeObserver.OnPreDrawListener preDraw;
    private void releaseLease() {
        if(owner!=this)return;
        owner=null;
        OrchardLiveTabs next=waiting.get();
        waiting.clear();
        if(next!=null)next.schedule();
    }
    private final Runnable updateTask=()->{posted=false;update();};
    public OrchardLiveTabs(FrameLayout root,FrameLayout wrapper,MainTabsLayout tabs,
                           BlurredBackgroundDrawable fallback,int inset,Source source) {
        this(root,wrapper,tabs,fallback,inset,adapt(source));
    }
    private OrchardLiveTabs(FrameLayout root,FrameLayout wrapper,MainTabsLayout tabs,
                           BlurredBackgroundDrawable fallback,int inset,java.util.function.Supplier<CaptureSource> source) {
        this.root=root;this.wrapper=wrapper;this.tabs=tabs;this.fallback=fallback;this.inset=inset;this.source=source;
        material=OrchardGlassOptions.material(root.getContext());
        preDraw=()->{
            if(texture!=null && (!eligible(page)||this.source.get()!=page)) {
                texture.setAlpha(0f);
                this.fallback.setOrchardLiveReplacement(false);
            }
            schedule(); return true;
        };
    }
    public void start() {
        active=true;
        root.getViewTreeObserver().addOnPreDrawListener(preDraw);
        schedule();
    }
    private void schedule() {
        if(active&&!posted){posted=true;root.post(updateTask);}
    }
    public void stop() {
        active=false;root.removeCallbacks(updateTask);posted=false;
        if(root.getViewTreeObserver().isAlive())root.getViewTreeObserver().removeOnPreDrawListener(preDraw);
        detach();
    }
    private boolean eligible(CaptureSource p) {
        return p!=null && p.view()!=null && root.isAttachedToWindow() && root.isShown()
            && tabs.isShown() && wrapper.isShown() && tabs.getAlpha()>=.999f
            && Math.abs(tabs.getScaleX()-1f)<.001f && Math.abs(tabs.getScaleY()-1f)<.001f
            && tabs.getWidth()>inset*2 && tabs.getHeight()>inset*2;
    }
    private boolean computeRegion(CaptureSource p) {
        if(!ViewPositionWatcher.computeRectInParent(tabs,wrapper,local))return false;
        local.inset(inset,inset);
        if(!ViewPositionWatcher.computeRectInParent(tabs,root,region)
            || !ViewPositionWatcher.computeRectInParent(p.view(),root,pageRect))return false;
        region.inset(inset,inset);
        region.offset(-pageRect.left,-pageRect.top);
        return !local.isEmpty()&&!region.isEmpty() && region.left>=-1 && region.top>=-1
            && region.right<=p.view().getWidth()+1 && region.bottom<=p.view().getHeight()+1;
    }
    private void update() {
        if(!active)return;
        CaptureSource current=source.get();
        if(!eligible(current)||!computeRegion(current)) { detach();return; }
        if(failed||retiring)return;
        int w=Math.round(local.width()),h=Math.round(local.height());
        if(w<=2||h<=2)return;
        if(texture!=null&&(page!=current||width!=w||height!=h)){detach();return;}
        if(texture==null){
            if(owner!=null&&owner!=this){waiting=new WeakReference<>(this);return;}
            owner=this;
            attach(current,w,h);return;
        }
        // Position follows the native wrapper; no layout requests on each scroll.
        float x=local.left,y=local.top;
        texture.setX(x);texture.setY(y);
        tabs.getOrchardSelectedBounds(selected);
        float center=selected.isEmpty()?.5f:Math.max(0,Math.min(1,(selected.centerX()-inset)/w));
        float sw=selected.isEmpty()?0:Math.min(1,selected.width()/w);
        int r=current.revision();
        if(texture.getAlpha()==0f){detach();schedule();return;}
        if(session!=null && (r!=lastPageRevision||region.left!=lastX||region.top!=lastY||center!=lastCenter||sw!=lastWidth)){
            lastPageRevision=r;lastX=region.left;lastY=region.top;lastCenter=center;lastWidth=sw;
            session.setLiveSelection(center,sw);
            session.request(++revision);
        }
    }
    private void attach(CaptureSource current,int w,int h) {
        page=current;width=w;height=h;
        TextureView target=new TextureView(root.getContext());
        texture=target;
        target.setOpaque(false);
        target.setClickable(false);
        target.setFocusable(false);
        target.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        target.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            private LegacyGlassSession owned;
            @Override public void onSurfaceTextureAvailable(SurfaceTexture surface,int tw,int th) {
                if(!active||texture!=target)return;
                owned=new LegacyGlassSession(surface,tw,th,++revision,true,message->{
                    if(message.startsWith("Glass unavailable"))root.post(()->{
                        if(texture==target){failed=!message.contains("Live source no longer eligible");detach();schedule();}
                    });
                },new LegacyGlassSession.LiveSource(){
                    @Override public boolean capture(Canvas canvas,int cw,int ch){
                        if(!active||texture!=target||source.get()!=current||!eligible(current)||!computeRegion(current))return false;
                        if(Math.abs(region.width()-w)>1||Math.abs(region.height()-h)>1)return false;
                        int save=canvas.save();
                        try {
                            canvas.scale(cw/region.width(),ch/region.height());
                            canvas.translate(-region.left,-region.top);
                            return current.capture(canvas,region);
                        }finally{canvas.restoreToCount(save);}
                    }
                    @Override public void released(){retiring=false;releaseLease();schedule();}
                });
                session=owned;
                lastPageRevision=current.revision();lastX=region.left;lastY=region.top;
                tabs.getOrchardSelectedBounds(selected);
                lastCenter=selected.isEmpty()?.5f:Math.max(0,Math.min(1,(selected.centerX()-inset)/w));
                lastWidth=selected.isEmpty()?0:Math.min(1,selected.width()/w);
                owned.setLiveSelection(lastCenter,lastWidth);
                owned.start();
                owned.setMaterial(material);
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s,int w,int h){
                if(owned!=null && (w!=width||h!=height))root.post(()->{if(texture==target){detach();schedule();}});
            }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s){
                fallback.setOrchardLiveReplacement(false);
                if(owned==null){releaseLease();return true;}
                if(session==owned)session=null;
                retiring=true;owned.closeAndReleaseOutput();owned=null;return false;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture s){
                if(active&&texture==target&&texture.getAlpha()>=.999f&&source.get()==current&&eligible(current))fallback.setOrchardLiveReplacement(true);
            }
        });
        // Insert behind the original foreground tab hierarchy, never as a GlassTabView child.
        wrapper.addView(target,0,new FrameLayout.LayoutParams(w,h,Gravity.TOP|Gravity.LEFT));
        target.setX(local.left);target.setY(local.top);
        target.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,orr,ob)->{if(texture==target){target.setX(local.left);target.setY(local.top);}});
    }
    private void detach() {
        fallback.setOrchardLiveReplacement(false);
        TextureView old=texture;texture=null;page=null;
        LegacyGlassSession oldSession=session;session=null;
        if(oldSession!=null){retiring=true;oldSession.close();}
        if(old!=null)wrapper.removeView(old);
        if(!retiring)releaseLease();
    }
}
