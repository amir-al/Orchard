/* Orchard Messenger experimental graphics code. GPL-3.0-or-later. */
package uz.unnarsx.cherrygram.glass;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.SeekBar;
import android.widget.TextView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

public final class OrchardGlassOptionsFragment extends BaseFragment {
    private LinearLayout panel;
    private SharedPreferences prefs;
    private Context context;
    private void option(String title,String key,boolean initial) {
        Switch sw=new Switch(context);
        sw.setText(title); sw.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        sw.setChecked(prefs.getBoolean(key,initial));
        panel.addView(sw,new LinearLayout.LayoutParams(-1,AndroidUtilities.dp(50)));
        sw.setOnCheckedChangeListener((b,v)->prefs.edit().putBoolean(key,v).apply());
    }
    private void slider(String title,String key,float initial) {
        TextView label=new TextView(context);
        label.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        int value=Math.round(prefs.getFloat(key,initial)*100);
        label.setText(title+" "+value+"%");
        panel.addView(label);
        SeekBar bar=new SeekBar(context); bar.setMax(100); bar.setProgress(value); panel.addView(bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){prefs.edit().putFloat(key,s.getProgress()/100f).apply();}
            public void onProgressChanged(SeekBar s,int progress,boolean user){label.setText(title+" "+progress+"%");if(user)prefs.edit().putFloat(key,progress/100f).apply();}
        });
    }
    @Override public View createView(Context ctx) {
        context=ctx; prefs=OrchardGlassOptions.prefs(ctx);
        actionBar.setTitle("Orchard Ultra Max");
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick(){
            @Override public void onItemClick(int id){if(id==-1)finishFragment();}
        });
        ScrollView root=new ScrollView(ctx);
        root.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        panel=new LinearLayout(ctx); panel.setOrientation(LinearLayout.VERTICAL);
        int pad=AndroidUtilities.dp(16); panel.setPadding(pad,pad,pad,pad); root.addView(panel);
        TextView note=new TextView(ctx);
        note.setText("Experimental real chat-list navigation only. Ultra Max material is used when enabled. Other pages and unsupported devices retain the original interface. Changes take effect when returning to the main tabs.");
        note.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText)); panel.addView(note);
        option("Enable live Ultra Max navigation","enabled",false);
        option("Two-pass Gaussian blur","gaussian",true);
        option("Seven-band spectral dispersion","spectral",true);
        option("Adaptive local tint","adaptive",true);
        option("Independent selected-tab refraction","inner",true);
        option("Secondary reflection","reflection",true);
        option("Enhanced rim lighting","rim",true);
        slider("Refraction","refraction",.85f);
        slider("Blur","blur",.65f);
        slider("Dispersion","dispersion",.55f);
        slider("Lighting","lighting",.9f);
        slider("Tint","tint",.32f);
        slider("Bevel","bevel",.72f);
        slider("Caustics","caustic",.65f);
        fragmentView=root; return root;
    }
}
