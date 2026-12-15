/* Orchard offline native-UI development fixture. GPL-3.0-or-later. */
package uz.unnarsx.cherrygram.offline;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MotionEvent;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.ChatMessageCell;
import org.telegram.ui.Cells.DialogCell;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.ui.Components.chat.ViewPositionWatcher;
import org.telegram.ui.Components.glass.GlassTabView;
import org.telegram.ui.MainTabsLayout;
import org.telegram.utils.glass.source.GlassSourceColor;
import uz.unnarsx.cherrygram.glass.OrchardLiveTabs;
import uz.unnarsx.cherrygram.glass.OrchardGlassSurfaces;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** All fixtures are local and ephemeral. No login, contact access, database seeding or sends. */
public final class OrchardOfflineActivity extends Activity {
    private static final String[] NAMES = {"Maya Chen","Studio North","Weekend plans","Daniel Rivera","Orchard design","Leila Morgan","Hiking club","Sofia Patel","Book exchange","Alex Kim","Travel notebook","Jordan Lee","Garden workshop","Nora Ellis","Project Atlas","Sam Taylor"};
    private static final String[] PREVIEWS = {"The new mockups are ready ✨","I left some feedback on the layout.","See you on Saturday at 10!","That looks much smoother now.","Can we try the darker theme?","Thanks! I'll check after lunch.","The route is about 8 km.","Here's the list for tomorrow.","I finished the last chapter.","Let's compare both versions.","Saved a few ideas for the trip.","That sounds great 👍","The seedlings are doing well.","I'll send the notes later.","The meeting moved to Friday.","Enjoy the rest of your day!"};
    private final ArrayList<DialogCell.CustomDialog> dialogs = new ArrayList<>();
    private final ArrayList<MessageObject> messages = new ArrayList<>();
    private FrameLayout root, wrapper;
    private CapturePage page;
    private RecyclerListView list;
    private MainTabsLayout tabs;
    private BlurredBackgroundDrawable fallback;
    private OrchardGlassSurfaces glass;
    private final ArrayList<OrchardGlassSurfaces.Target> chrome=new ArrayList<>(),conversation=new ArrayList<>(),overlays=new ArrayList<>();
    private TextView heading,glassButton,status,folderButton,backButton;
    private LinearLayout searchRow,composer;
    private FrameLayout modal;
    private EditText search;
    private String query="";
    private int folder;
    private int selectedTab, activeChat=-1;
    private boolean resumed, ultra=true, dark;
    private int dp(float value){return AndroidUtilities.dp(value);}
    private int color(int key){return Theme.getColor(key);}
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (!ApplicationLoader.isOrchardOfflineDevelopment() ||
            checkSelfPermission(Manifest.permission.INTERNET)==PackageManager.PERMISSION_GRANTED) {
            throw new IllegalStateException("Offline manifest isolation is missing");
        }
        int now=(int)(System.currentTimeMillis()/1000);
        for(int i=0;i<160;i++){
            DialogCell.CustomDialog d=new DialogCell.CustomDialog();
            d.id=100000+i; d.name=NAMES[i%NAMES.length]+(i<NAMES.length?"":" · "+(i/NAMES.length+1));
            d.message=PREVIEWS[i%PREVIEWS.length]; d.date=now-i*1739;
            d.unread_count=i%4==0?1+i%19:0; d.pinned=i<3; d.muted=i%7==0;
            d.type=i%5==0?1:0; d.isMedia=false; d.verified=false;
            dialogs.add(d);
        }
        dark=getPreferences(MODE_PRIVATE).getBoolean("dark",false);
        ultra=getPreferences(MODE_PRIVATE).getBoolean("ultra",true);
        applyTheme();
        build();
    }
    private void applyTheme(){
        Theme.ThemeInfo info=Theme.getTheme(dark?"Dark Blue":"Blue");
        if(info!=null)Theme.applyTheme(info,false,dark);
        Theme.createDialogsResources(this);
        Theme.createChatResources(this,false);
        getWindow().setStatusBarColor(color(Theme.key_windowBackgroundWhite));
        getWindow().setNavigationBarColor(color(Theme.key_windowBackgroundWhite));
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
    private GradientDrawable pill(float radius) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color(Theme.key_windowBackgroundWhite));
        bg.setCornerRadius(dp(radius));
        bg.setStroke(dp(.65f),dark?0x405e7897:0x28738da4);
        return bg;
    }
    private void glassTarget(View v,ArrayList<OrchardGlassSurfaces.Target> group,float corner,int inset) {
        group.add(new OrchardGlassSurfaces.Target(v,corner,inset));
    }
    private TextView control(String text,int size,Runnable action) {
        TextView v=new TextView(this);
        v.setText(text);v.setTextSize(size);v.setGravity(Gravity.CENTER);
        v.setTextColor(color(Theme.key_windowBackgroundWhiteBlackText));
        v.setPadding(dp(8),0,dp(8),0);v.setBackground(pill(32));
        v.setContentDescription(text);
        if(action!=null){v.setOnClickListener(w->action.run());v.setFocusable(true);}
        return v;
    }
    private LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
    private void rowItem(LinearLayout row,View v,int width,int height,float weight,int gap){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(width<0?width:dp(width),dp(height),weight);
        lp.rightMargin=dp(gap);row.addView(v,lp);
    }
    private void publishTargets(){
        if(glass==null)return;
        ArrayList<OrchardGlassSurfaces.Target> all=new ArrayList<>(chrome);
        all.addAll(conversation);all.addAll(overlays);glass.setTargets(all);
    }
    private void toggleUltra(){
        ultra=!ultra;getPreferences(MODE_PRIVATE).edit().putBoolean("ultra",ultra).apply();
        glassButton.setText(ultra?"Ultra Max: ON":"Ultra Max: OFF");stopGlass();startGlass();
    }
    private void toggleTheme(){
        dark=!dark;getPreferences(MODE_PRIVATE).edit().putBoolean("dark",dark).apply();applyTheme();build();
    }
    private void build(){
        stopGlass();chrome.clear();conversation.clear();overlays.clear();modal=null;composer=null;
        root=new FrameLayout(this);
        root.setFocusableInTouchMode(true);
        root.setBackgroundColor(color(Theme.key_windowBackgroundWhite));
        root.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(root);root.requestFocus();
        page=new CapturePage();root.addView(page,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout header=new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);header.setPadding(dp(12),dp(8),dp(12),0);
        LinearLayout titleRow=row();
        backButton=control("‹",30,()->{if(activeChat>=0){activeChat=-1;hideKeyboard();showPage();}else openSettings();});
        backButton.setContentDescription("Back or offline controls");
        rowItem(titleRow,backButton,44,44,0,6);glassTarget(backButton,chrome,1f,0);
        heading=control("Orchard Offline",18,null);heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        heading.setSingleLine(true);rowItem(titleRow,heading,0,44,1,6);glassTarget(heading,chrome,1f,0);
        TextView more=control("⋯",24,this::openSettings);more.setContentDescription("Offline settings and actions");
        rowItem(titleRow,more,44,44,0,0);glassTarget(more,chrome,1f,0);
        header.addView(titleRow);
        LinearLayout tools=row();tools.setPadding(0,dp(6),0,0);
        glassButton=control(ultra?"Ultra Max: ON":"Ultra Max: OFF",12,this::toggleUltra);
        rowItem(tools,glassButton,0,32,1,6);glassTarget(glassButton,chrome,1f,0);
        status=control(ultra?"Preparing":"Classic",11,null);
        rowItem(tools,status,0,32,1,6);glassTarget(status,chrome,1f,0);
        TextView themeButton=control(dark?"☀":"☾",20,this::toggleTheme);
        themeButton.setContentDescription("Toggle light or dark theme");
        rowItem(tools,themeButton,44,32,0,0);glassTarget(themeButton,chrome,1f,0);
        header.addView(tools);
        searchRow=row();searchRow.setPadding(0,dp(6),0,0);
        search=new EditText(this);
        search.setSingleLine(true);search.setTextSize(15);search.setPadding(dp(16),0,dp(12),0);
        search.setTextColor(color(Theme.key_windowBackgroundWhiteBlackText));
        search.setHintTextColor(color(Theme.key_windowBackgroundWhiteGrayText));
        search.setHint("Search conversations");search.setBackground(pill(24));search.setText(query);
        search.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){query=s.toString();if(activeChat<0&&list!=null)bindDialogs();}
            @Override public void afterTextChanged(Editable e){}
        });
        rowItem(searchRow,search,0,42,1,6);glassTarget(search,chrome,1f,0);
        folderButton=control(folder==0?"All":folder==1?"Unread":"Pinned",13,()->{
            folder=(folder+1)%3;folderButton.setText(folder==0?"All":folder==1?"Unread":"Pinned");
            if(activeChat<0&&list!=null)bindDialogs();
        });
        rowItem(searchRow,folderButton,72,42,0,0);glassTarget(folderButton,chrome,1f,0);
        header.addView(searchRow);
        root.addView(header,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        wrapper=new FrameLayout(this);
        wrapper.setClipChildren(false);wrapper.setClipToPadding(false);
        tabs=new MainTabsLayout(this,null);
        tabs.setClipChildren(false);tabs.setPadding(dp(10),dp(10),dp(10),dp(10));tabs.setMaxWidth(dp(340));
        GlassTabView.TabAnimation[] icons={GlassTabView.TabAnimation.CHATS,GlassTabView.TabAnimation.CONTACTS,GlassTabView.TabAnimation.CALLS,GlassTabView.TabAnimation.SETTINGS};
        int[] labels={R.string.MainTabsChats,R.string.MainTabsContacts,R.string.MainTabsCalls,R.string.Settings};
        for(int i=0;i<icons.length;i++){
            final int index=i;
            GlassTabView tab=GlassTabView.createMainTab(this,null,icons[i],labels[i]);
            tab.setOnClickListener(v->{activeChat=-1;selectedTab=index;tabs.setTabSelected(v,true);hideKeyboard();showPage();});
            tabs.addView(tab);tabs.setViewVisible(tab,true,false);
            if(i==0)tab.setCounter("12",false,false);
        }
        tabs.setTabSelected(tabs.getChildAt(selectedTab),false);
        GlassSourceColor solid=new GlassSourceColor();solid.setColor(color(Theme.key_windowBackgroundWhite));
        BlurredBackgroundDrawableViewFactory factory=new BlurredBackgroundDrawableViewFactory(new ViewPositionWatcher(root),root,solid);
        fallback=factory.create(tabs,BlurredBackgroundProviderImpl.mainTabs(null));
        fallback.setRadius(dp(28));fallback.setPadding(dp(6));tabs.setBackground(fallback);
        glassTarget(tabs,chrome,1f,dp(6));
        wrapper.addView(tabs,new FrameLayout.LayoutParams(-1,dp(68),Gravity.CENTER));
        FrameLayout.LayoutParams wp=new FrameLayout.LayoutParams(-1,dp(68),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        wp.bottomMargin=dp(4);root.addView(wrapper,wp);
        showPage();
    }
    private RecyclerListView newList(){
        RecyclerListView view=new RecyclerListView(this);
        view.setLayoutManager(new LinearLayoutManager(this));
        view.setClipToPadding(false);
        view.setPadding(0,dp(148),0,dp(80));
        view.addOnScrollListener(new RecyclerView.OnScrollListener(){
            @Override public void onScrolled(RecyclerView r,int dx,int dy){page.changed();}
        });
        page.addView(view,new FrameLayout.LayoutParams(-1,-1));
        return view;
    }
    private void showPage(){
        closeModal();conversation.clear();
        if(composer!=null){root.removeView(composer);composer=null;}
        page.removeAllViews();
        page.setBackgroundColor(color(Theme.key_windowBackgroundWhite));
        wrapper.setVisibility(activeChat>=0?View.GONE:View.VISIBLE);
        searchRow.setVisibility(activeChat>=0?View.GONE:View.VISIBLE);
        backButton.setText(activeChat>=0?"‹":"☰");
        heading.setText(activeChat>=0?dialogs.get(activeChat).name:new String[]{"Chats","Contacts","Calls","Settings"}[selectedTab]+" · Offline");
        list=newList();
        if(activeChat>=0){
            page.setBackgroundColor(dark?0xff152433:0xffd7e6cc);
            list.setPadding(0,dp(96),0,dp(76));
            list.setAdapter(new MessagesAdapter());
            list.scrollToPosition(Math.max(0,messages.size()-1));
            list.setOnItemLongClickListener((RecyclerListView.OnItemLongClickListener)(v,pos)->{openMessageMenu(pos);return true;});
            addComposer();
        }else bindDialogs();
        page.changed();publishTargets();startGlass();
    }
    private void bindDialogs(){
        if(list==null||activeChat>=0)return;
        final ArrayList<DialogCell.CustomDialog> visible=new ArrayList<>();
        String q=query.toLowerCase(Locale.ROOT).trim();
        for(int i=0;i<dialogs.size();i++){
            DialogCell.CustomDialog d=dialogs.get(i);
            boolean tab=selectedTab==0||selectedTab==1&&i%2==0||selectedTab==2&&i%3==0||selectedTab==3&&i<12;
            boolean filter=folder==0||folder==1&&d.unread_count>0||folder==2&&d.pinned;
            if(tab&&filter&&(q.isEmpty()||d.name.toLowerCase(Locale.ROOT).contains(q)||d.message.toLowerCase(Locale.ROOT).contains(q)))visible.add(d);
        }
        list.setAdapter(new DialogAdapter(visible));
        list.setOnItemClickListener((RecyclerListView.OnItemClickListener)(v,pos)->{
            if(pos>=0&&pos<visible.size()){hideKeyboard();openChat(dialogs.indexOf(visible.get(pos)));}
        });
        list.setOnItemLongClickListener((RecyclerListView.OnItemLongClickListener)(v,pos)->{
            if(pos<0||pos>=visible.size())return false;
            DialogCell.CustomDialog d=visible.get(pos);
            openPanel(d.name,new String[]{d.pinned?"Unpin":"Pin",d.muted?"Unmute":"Mute","Mark read","Open chat"},
                new Runnable[]{()->{d.pinned=!d.pinned;bindDialogs();},()->{d.muted=!d.muted;bindDialogs();},()->{d.unread_count=0;bindDialogs();},()->openChat(dialogs.indexOf(d))});
            return true;
        });
        page.changed();
    }
    private void hideKeyboard(){
        View focus=getCurrentFocus();
        if(focus!=null){InputMethodManager ime=(InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);if(ime!=null)ime.hideSoftInputFromWindow(focus.getWindowToken(),0);focus.clearFocus();}
    }
    private void openSettings(){
        openPanel("Orchard · Offline controls",new String[]{ultra?"Disable Ultra Max":"Enable Ultra Max",dark?"Light appearance":"Dark appearance","Reset conversation filter","Close"},
            new Runnable[]{this::toggleUltra,this::toggleTheme,()->{folder=0;search.setText("");folderButton.setText("All");bindDialogs();},()->{}});
    }
    private void openMessageMenu(int pos){
        if(pos<0||pos>=messages.size())return;
        openPanel("Local message actions",new String[]{"👍  React","♡  Like","Reply locally","Delete local message"},
            new Runnable[]{()->addLocal("👍"),()->addLocal("♡"),()->addLocal("Reply to message "+(pos+1)),()->{if(pos<messages.size()){messages.remove(pos);list.getAdapter().notifyItemRemoved(pos);page.changed();}}});
    }
    private void openPanel(String title,String[] names,Runnable[] actions){
        closeModal();hideKeyboard();
        modal=new FrameLayout(this);modal.setClickable(true);modal.setOnClickListener(v->closeModal());
        root.addView(modal,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(pill(28));panel.setPadding(dp(16),dp(14),dp(16),dp(14));panel.setClickable(true);
        TextView label=new TextView(this);label.setText(title);label.setTextSize(18);label.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        label.setTextColor(color(Theme.key_windowBackgroundWhiteBlackText));label.setGravity(Gravity.CENTER);
        panel.addView(label,new LinearLayout.LayoutParams(-1,dp(40)));
        for(int i=0;i<names.length;i++){
            final Runnable action=actions[i];
            TextView item=new TextView(this);item.setText(names[i]);item.setTextSize(16);item.setGravity(Gravity.CENTER_VERTICAL);
            item.setTextColor(color(Theme.key_windowBackgroundWhiteBlackText));item.setPadding(dp(14),0,dp(14),0);
            item.setOnClickListener(v->{closeModal();action.run();});item.setFocusable(true);
            panel.addView(item,new LinearLayout.LayoutParams(-1,dp(48)));
        }
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        lp.leftMargin=dp(16);lp.rightMargin=dp(16);lp.bottomMargin=dp(activeChat>=0?76:86);
        modal.addView(panel,lp);glassTarget(panel,overlays,.32f,0);
        // Keep only the modal lens when it is open, avoiding overlapping unrelated glass geometry.
        if(glass!=null)glass.setTargets(overlays);page.changed();
    }
    private void closeModal(){
        if(modal!=null){root.removeView(modal);modal=null;overlays.clear();publishTargets();}
    }
    private void openChat(int index){
        if(index<0)return;
        activeChat=index;messages.clear();
        for(int i=0;i<36;i++)messages.add(message(PREVIEWS[(index+i)%PREVIEWS.length],i%3==0,i));
        showPage();
    }
    private MessageObject message(String text,boolean outgoing,int index){
        TLRPC.TL_message m=new TLRPC.TL_message();
        m.id=index+1;m.date=(int)(System.currentTimeMillis()/1000)-Math.max(0,36-index)*95;
        m.message=text;m.flags=259;m.out=outgoing;
        m.dialog_id=100000+Math.max(0,activeChat);
        m.media=new TLRPC.TL_messageMediaEmpty();
        m.from_id=new TLRPC.TL_peerUser();m.from_id.user_id=outgoing?0:m.dialog_id;
        m.peer_id=new TLRPC.TL_peerUser();m.peer_id.user_id=outgoing?m.dialog_id:0;
        return new MessageObject(0,m,true,false);
    }
    private void addLocal(String text){
        text=text.trim();if(text.isEmpty()||messages.size()>=300||activeChat<0)return;
        messages.add(message(text,true,messages.size()));list.getAdapter().notifyItemInserted(messages.size()-1);
        list.scrollToPosition(messages.size()-1);page.changed();
    }
    private void addComposer(){
        // Local-only interactive input and real glass chrome; no network send.
        composer=row();composer.setPadding(dp(12),dp(4),dp(12),dp(6));
        TextView attachment=control("+",28,()->openPanel("Local attachments",new String[]{"Photo placeholder","Document placeholder","Voice placeholder","Cancel"},
            new Runnable[]{()->addLocal("📷  Photo (offline fixture)"),()->addLocal("📄  Document (offline fixture)"),()->addLocal("🎙  Voice message (offline fixture)"),()->{}}));
        attachment.setContentDescription("Add local attachment");rowItem(composer,attachment,44,50,0,6);
        EditText input=new EditText(this);input.setSingleLine(true);input.setTextSize(16);
        input.setPadding(dp(16),0,dp(10),0);input.setHint("Message · local only");
        input.setHintTextColor(color(Theme.key_windowBackgroundWhiteGrayText));
        input.setTextColor(color(Theme.key_windowBackgroundWhiteBlackText));input.setBackground(pill(28));
        rowItem(composer,input,0,50,1,6);
        TextView send=control("↑",28,()->{String value=input.getText().toString();if(!value.trim().isEmpty()){addLocal(value);input.setText("");}});
        send.setContentDescription("Add local message");rowItem(composer,send,48,50,0,0);
        conversation.add(new OrchardGlassSurfaces.Target(composer,attachment,input,send));
        root.addView(composer,new FrameLayout.LayoutParams(-1,dp(64),Gravity.BOTTOM));
    }
    private final class DialogAdapter extends RecyclerListView.SelectionAdapter{
        final List<DialogCell.CustomDialog> rows;
        DialogAdapter(List<DialogCell.CustomDialog> rows){this.rows=rows;}
        @Override public int getItemCount(){return rows.size();}
        @Override public boolean isEnabled(RecyclerView.ViewHolder holder){return true;}
        @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent,int type){
            DialogCell cell=new DialogCell(null,OrchardOfflineActivity.this,false,false);
            cell.setLayoutParams(new RecyclerView.LayoutParams(-1,-2));return new RecyclerListView.Holder(cell);
        }
        @Override public void onBindViewHolder(RecyclerView.ViewHolder h,int i){
            DialogCell c=(DialogCell)h.itemView;c.useSeparator=i!=rows.size()-1;c.setDialog(rows.get(i));
        }
    }
    private final class MessagesAdapter extends RecyclerListView.SelectionAdapter{
        @Override public int getItemCount(){return messages.size();}
        @Override public boolean isEnabled(RecyclerView.ViewHolder holder){return true;}
        @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent,int type){
            ChatMessageCell c=new ChatMessageCell(OrchardOfflineActivity.this,0,false,null,null);
            c.setDelegate(new ChatMessageCell.ChatMessageCellDelegate(){});
            c.setFullyDraw(true);c.setLayoutParams(new RecyclerView.LayoutParams(-1,-2));
            return new RecyclerListView.Holder(c);
        }
        @Override public void onBindViewHolder(RecyclerView.ViewHolder h,int i){
            ((ChatMessageCell)h.itemView).setMessageObject(messages.get(i),null,false,false,false);
        }
    }
    private final class CapturePage extends FrameLayout implements OrchardLiveTabs.CaptureSource{
        int revision;boolean recording;
        CapturePage(){super(OrchardOfflineActivity.this);}
        void changed(){revision++;invalidate();}
        @Override protected void dispatchDraw(Canvas canvas){if(!recording)revision++;super.dispatchDraw(canvas);}
        @Override public View view(){return this;}
        @Override public int revision(){return revision;}
        @Override public boolean capture(Canvas canvas,RectF region){
            if(recording||!canvas.isHardwareAccelerated()||!isAttachedToWindow())return false;
            recording=true;int save=canvas.save();
            try{canvas.clipRect(region);draw(canvas);return true;}
            finally{canvas.restoreToCount(save);recording=false;}
        }
    }
    private void startGlass(){
        if(!resumed||!ultra||glass!=null||root==null){if(!ultra&&status!=null)status.setText("Classic");return;}
        glass=new OrchardGlassSurfaces(root,page,text->{
            if(status!=null)status.setText(text.replace("Ultra Max · ",""));
        });
        publishTargets();glass.start();
    }
    private void stopGlass(){if(glass!=null){glass.stop();glass=null;}}
    @Override public boolean dispatchTouchEvent(MotionEvent event){if(glass!=null)glass.onTouch(event);return super.dispatchTouchEvent(event);}
    @Override protected void onResume(){super.onResume();resumed=true;startGlass();}
    @Override protected void onPause(){resumed=false;stopGlass();super.onPause();}
    @Override protected void onDestroy(){stopGlass();super.onDestroy();}
    @Override public void onBackPressed(){if(modal!=null){closeModal();}else if(activeChat>=0){activeChat=-1;hideKeyboard();showPage();}else super.onBackPressed();}
}
