/* Orchard Messenger experimental graphics code. GPL-3.0-or-later. */
package uz.unnarsx.cherrygram.glass;

/** Pure geometry shared by live UI collection, GL viewports and host regression tests. */
final class GlassSurfaceGeometry {
    static boolean fits(int left,int top,int width,int height,int pageWidth,int pageHeight) {
        return left>=0&&top>=0&&width>2&&height>2&&pageWidth>0&&pageHeight>0
                &&(long)left+width<=pageWidth&&(long)top+height<=pageHeight;
    }
    static int glBottom(int top,int height,int pageHeight) {
        return pageHeight-top-height;
    }
    static boolean validCompound(float total,float left,float middle,float right,float gap1,float gap2) {
        return Float.isFinite(total)&&total>2&&left>2&&middle>2&&right>2
                &&gap1>=0&&gap2>=0&&Math.abs(gap1-gap2)<=2
                &&Math.abs(total-left-middle-right-gap1-gap2)<=2;
    }
}
