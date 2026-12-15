/* Orchard offline native-UI development fixture. GPL-3.0-or-later. */
package uz.unnarsx.cherrygram.offline;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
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
import java.util.ArrayList;
import java.util.List;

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
    private OrchardLiveTabs glass;
    private TextView heading;
    private Button glassButton;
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
    private void build(){
        stopGlass();
        root=new FrameLayout(this);
        root.setBackgroundColor(color(Theme.key_windowBackgroundWhite));
        root.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(root);
        page=new CapturePage();
        root.addView(page,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout header=new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackgroundColor(color(Theme.key_windowBackgroundWhite));
        heading=new TextView(this);
        heading.setTextColor(color(Theme.key_windowBackgroundWhiteBlackText));
        heading.setTextSize(20);heading.setPadding(dp(16),dp(8),dp(16),dp(2));
        header.addView(heading,new LinearLayout.LayoutParams(-1,dp(38)));
        LinearLayout tools=new LinearLayout(this);
        glassButton=new Button(this);glassButton.setAllCaps(false);
        glassButton.setText(ultra?"Ultra Max: ON":"Ultra Max: OFF");
        glassButton.setOnClickListener(v->{ultra=!ultra;getPreferences(MODE_PRIVATE).edit().putBoolean("ultra",ultra).apply();glassButton.setText(ultra?"Ultra Max: ON":"Ultra Max: OFF");stopGlass();startGlass();});
        tools.addView(glassButton,new LinearLayout.LayoutParams(0,dp(46),1));
        Button themeButton=new Button(this);themeButton.setAllCaps(false);themeButton.setText(dark?"Light":"Dark");
        themeButton.setOnClickListener(v->{dark=!dark;getPreferences(MODE_PRIVATE).edit().putBoolean("dark",dark).apply();applyTheme();build();});
        tools.addView(themeButton,new LinearLayout.LayoutParams(0,dp(46),1));
        header.addView(tools);
        root.addView(header,new FrameLayout.LayoutParams(-1,dp(84),Gravity.TOP));
        wrapper=new FrameLayout(this);
        wrapper.setClipChildren(false);wrapper.setClipToPadding(false);
        tabs=new MainTabsLayout(this,null);
        tabs.setClipChildren(false);tabs.setPadding(dp(10),dp(10),dp(10),dp(10));tabs.setMaxWidth(dp(340));
        GlassTabView.TabAnimation[] icons={GlassTabView.TabAnimation.CHATS,GlassTabView.TabAnimation.CONTACTS,GlassTabView.TabAnimation.CALLS,GlassTabView.TabAnimation.SETTINGS};
        int[] labels={R.string.MainTabsChats,R.string.MainTabsContacts,R.string.MainTabsCalls,R.string.Settings};
        for(int i=0;i<icons.length;i++){
            final int index=i;
            GlassTabView tab=GlassTabView.createMainTab(this,null,icons[i],labels[i]);
            tab.setOnClickListener(v->{activeChat=-1;selectedTab=index;tabs.setTabSelected(v,true);showPage();});
            tabs.addView(tab);tabs.setViewVisible(tab,true,false);
            if(i==0)tab.setCounter("12",false,false);
        }
        tabs.setTabSelected(tabs.getChildAt(selectedTab),false);
        GlassSourceColor solid=new GlassSourceColor();solid.setColor(color(Theme.key_windowBackgroundWhite));
        BlurredBackgroundDrawableViewFactory factory=new BlurredBackgroundDrawableViewFactory(new ViewPositionWatcher(root),root,solid);
        fallback=factory.create(tabs,BlurredBackgroundProviderImpl.mainTabs(null));
        fallback.setRadius(dp(28));fallback.setPadding(dp(6));tabs.setBackground(fallback);
        wrapper.addView(tabs,new FrameLayout.LayoutParams(-1,dp(68),Gravity.CENTER));
        FrameLayout.LayoutParams wp=new FrameLayout.LayoutParams(-1,dp(68),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        wp.bottomMargin=dp(4);root.addView(wrapper,wp);
        showPage();
    }
    private RecyclerListView newList(){
        RecyclerListView view=new RecyclerListView(this);
        view.setLayoutManager(new LinearLayoutManager(this));
        view.setClipToPadding(false);
        view.setPadding(0,dp(84),0,dp(80));
        view.addOnScrollListener(new RecyclerView.OnScrollListener(){
            @Override public void onScrolled(RecyclerView r,int dx,int dy){page.changed();}
        });
        page.addView(view,new FrameLayout.LayoutParams(-1,-1));
        return view;
    }
    private void showPage(){
        stopGlass();
        page.removeAllViews();
        page.setBackgroundColor(color(Theme.key_windowBackgroundWhite));
        wrapper.setVisibility(activeChat>=0?View.GONE:View.VISIBLE);
        heading.setText(activeChat>=0?"‹ "+dialogs.get(activeChat).name:"Orchard Offline · "+new String[]{"Chats","Contacts","Calls","Settings"}[selectedTab]);
        heading.setOnClickListener(v->{if(activeChat>=0){activeChat=-1;showPage();}});
        list=newList();
        if(activeChat>=0){
            page.setBackgroundColor(dark?0xff152433:0xffd7e6cc);
            list.setPadding(0,dp(90),0,dp(64));
            list.setAdapter(new MessagesAdapter());
            list.scrollToPosition(Math.max(0,messages.size()-1));
            addComposer();
        }else{
            final ArrayList<DialogCell.CustomDialog> visible=new ArrayList<>();
            for(int i=0;i<dialogs.size();i++){
                if(selectedTab==0||selectedTab==1&&i%2==0||selectedTab==2&&i%3==0||selectedTab==3&&i<12)visible.add(dialogs.get(i));
            }
            list.setAdapter(new DialogAdapter(visible));
            list.setOnItemClickListener((RecyclerListView.OnItemClickListener)(v,pos)->{
                if(pos<0||pos>=visible.size())return;
                openChat(dialogs.indexOf(visible.get(pos)));
            });
        }
        page.changed();
        startGlass();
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
    private void addComposer(){
        // Local-only input fixture; real ChatActivityEnterView is not yet isolated from accounts.
        LinearLayout composer=new LinearLayout(this);
        composer.setGravity(Gravity.CENTER_VERTICAL);composer.setPadding(dp(8),0,dp(8),0);
        composer.setBackgroundColor(color(Theme.key_windowBackgroundWhite));
        EditText input=new EditText(this);input.setSingleLine(false);input.setMaxLines(3);
        input.setHint("Local message (not sent)");input.setTextColor(color(Theme.key_windowBackgroundWhiteBlackText));
        composer.addView(input,new LinearLayout.LayoutParams(0,-2,1));
        Button send=new Button(this);send.setText("Add");
        send.setOnClickListener(v->{String text=input.getText().toString().trim();if(text.isEmpty()||messages.size()>=300)return;
            messages.add(message(text,true,messages.size()));list.getAdapter().notifyItemInserted(messages.size()-1);
            list.scrollToPosition(messages.size()-1);input.setText("");page.changed();});
        composer.addView(send,new LinearLayout.LayoutParams(-2,-2));
        page.addView(composer,new FrameLayout.LayoutParams(-1,dp(60),Gravity.BOTTOM));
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
        @Override public boolean isEnabled(RecyclerView.ViewHolder holder){return false;}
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
        if(!resumed||!ultra||activeChat>=0||glass!=null||root==null)return;
        glass=OrchardLiveTabs.forOffline(root,wrapper,tabs,fallback,dp(6),()->activeChat<0?page:null);
        glass.start();
    }
    private void stopGlass(){if(glass!=null){glass.stop();glass=null;}}
    @Override protected void onResume(){super.onResume();resumed=true;startGlass();}
    @Override protected void onPause(){resumed=false;stopGlass();super.onPause();}
    @Override protected void onDestroy(){stopGlass();super.onDestroy();}
    @Override public void onBackPressed(){if(activeChat>=0){activeChat=-1;showPage();}else super.onBackPressed();}
}
