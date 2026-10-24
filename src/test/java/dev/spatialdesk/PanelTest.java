package dev.spatialdesk;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import java.awt.image.BufferedImage;
import static org.junit.jupiter.api.Assertions.*;

class PanelTest {
    @Test void titleBarAndRimReserveGlassWhileApplicationStaysOpaque() {
        var input=new BufferedImage(160,90,BufferedImage.TYPE_INT_RGB);
        var image=Panel.compose(input,"test","ready");
        assertEquals(0,image.getRGB(700,50)>>>24,"title-bar background comes from world glass");
        assertEquals(0,image.getRGB(6,300)>>>24,"left rim is glass");
        assertEquals(0,image.getRGB(500,614)>>>24,"bottom rim is glass");
        assertEquals(255,image.getRGB(500,300)>>>24,"application must stay opaque");
    }
    @Test void zeroAlphaCaptureKeepsRgbAndMakesContentOpaque() {
        var source=new BufferedImage(160,90,BufferedImage.TYPE_INT_ARGB);
        int[] rgb=new int[160*90];java.util.Arrays.fill(rgb,0x001a72d4);
        source.setRGB(0,0,160,90,rgb,0,160);
        var result=Panel.compose(source,"窗口","ready");
        assertEquals(0xff1a72d4,result.getRGB(480,300));
        assertEquals(0,result.getRGB(0,0)>>>24);
    }
    @Test void blackAndWhiteCaptureAreBothFullyOpaque() {
        var source=new BufferedImage(160,90,BufferedImage.TYPE_INT_ARGB);
        source.setRGB(80,45,0x00ffffff);
        var result=Panel.compose(source,"窗口","ready");
        assertEquals(255,result.getRGB(100,200)>>>24);
        assertEquals(0xff000000,result.getRGB(100,200));
    }
    @Test void intersectsAtExpectedDistanceAndRejectsOutsideAndBehind() {
        Panel p=new Panel("test","minecraft:overworld",new Vec3(0,0,5),180);
        assertEquals(5,p.hit(Vec3.ZERO,new Vec3(0,0,1)),1e-6);
        assertEquals(Double.POSITIVE_INFINITY,p.hit(new Vec3(20,0,0),new Vec3(0,0,1)));
        assertEquals(Double.POSITIVE_INFINITY,p.hit(Vec3.ZERO,new Vec3(0,0,-1)));
        assertEquals(Double.POSITIVE_INFINITY,p.hit(Vec3.ZERO,new Vec3(1,0,0)));
    }
    @Test void rotatedPanelMatchesWorldPlane() {
        Panel p=new Panel("test","minecraft:overworld",new Vec3(5,0,0),90);
        assertEquals(5,p.hit(Vec3.ZERO,new Vec3(1,0,0)),1e-6);
        assertEquals(Double.POSITIVE_INFINITY,p.hit(new Vec3(0,0,20),new Vec3(1,0,0)));
    }
    @Test void framePreservesImageAndRoundedTransparentCorners() {
        BufferedImage source=new BufferedImage(160,90,BufferedImage.TYPE_INT_RGB);
        var g=source.createGraphics();g.setColor(java.awt.Color.RED);g.fillRect(0,0,160,90);g.dispose();
        BufferedImage out=Panel.compose(source,"测试窗口","ready");
        assertEquals(984,out.getWidth());assertEquals(664,out.getHeight());
        assertEquals(0,out.getRGB(0,0)>>>24);
        assertEquals(0xffff0000,out.getRGB(480,300));
    }
    @Test void placeholderHasVisibleContentAndBoundedDimensions() {
        var image=Panel.compose(null,"应用","请重新绑定");
        assertEquals(664,image.getHeight());
        assertTrue((image.getRGB(480,300)>>>24)>200);
    }
}
