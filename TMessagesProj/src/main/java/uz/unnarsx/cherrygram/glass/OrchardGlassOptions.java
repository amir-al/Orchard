/* Orchard Messenger experimental graphics code. GPL-3.0-or-later. */
package uz.unnarsx.cherrygram.glass;

import android.content.Context;
import android.content.SharedPreferences;

public final class OrchardGlassOptions {
    private OrchardGlassOptions() {}
    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("orchard_live_glass",Context.MODE_PRIVATE);
    }
    public static boolean enabled(Context context) { return prefs(context).getBoolean("enabled",false); }
    static LegacyGlassSession.Material material(Context context) {
        SharedPreferences p=prefs(context);
        return new LegacyGlassSession.Material(3,p.getFloat("refraction",.85f),p.getFloat("blur",.65f),
            p.getFloat("dispersion",.55f),p.getFloat("lighting",.9f),p.getFloat("tint",.32f),0,
            p.getFloat("bevel",.72f),p.getBoolean("spectral",true),p.getBoolean("adaptive",true),
            p.getBoolean("inner",true),p.getBoolean("reflection",true),p.getBoolean("rim",true),0,2.28f,
            p.getBoolean("gaussian",true),false,p.getFloat("caustic",.65f),0);
    }
}
