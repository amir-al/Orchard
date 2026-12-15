package uz.unnarsx.cherrygram.glass;
public final class GlassSurfaceGeometryTest {
    private static void expect(boolean v,String message){if(!v)throw new AssertionError(message);}
    public static void main(String[] args) {
        expect(GlassSurfaceGeometry.fits(0,0,1080,2340,1080,2340),"whole page");
        expect(GlassSurfaceGeometry.fits(24,18,1032,120,1080,2340),"header");
        expect(GlassSurfaceGeometry.fits(24,2120,1032,140,1080,2340),"composer");
        expect(!GlassSurfaceGeometry.fits(0,0,2,100,1080,2340),"too small");
        expect(!GlassSurfaceGeometry.fits(-1,0,10,10,1080,2340),"negative");
        expect(!GlassSurfaceGeometry.fits(0,2250,1080,140,1080,2340),"clipped by keyboard");
        expect(!GlassSurfaceGeometry.fits(Integer.MAX_VALUE,0,100,100,1080,2340),"overflow");
        expect(GlassSurfaceGeometry.glBottom(0,120,2340)==2220,"top viewport");
        expect(GlassSurfaceGeometry.glBottom(2220,120,2340)==0,"bottom viewport");
        expect(GlassSurfaceGeometry.validCompound(1000,120,720,128,16,16),"three controls");
        expect(!GlassSurfaceGeometry.validCompound(1000,120,720,128,-1,33),"overlap");
        expect(!GlassSurfaceGeometry.validCompound(1000,120,720,128,8,24),"unequal gaps");
        expect(!GlassSurfaceGeometry.validCompound(1000,120,1,128,16,16),"collapsed input");
        expect(!GlassSurfaceGeometry.validCompound(Float.NaN,120,720,128,16,16),"nonfinite");
        expect(!GlassSurfaceGeometry.validCompound(1001,120,720,128,1,1),"incorrect total");
        System.out.println("Shared glass surface geometry: 15 cases passed.");
    }
}
