package dev.spatialdesk;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DepthMappingTest {
 @Test void usesActualRoundedInternalResolution(){var m=DepthMapping.checked(1280f/1920,720f/1080,1280,720,1f/1920,-1f/1080,1920,1080,false);assertEquals(2f/3,m.scaleX(),1e-6);assertEquals(.5f/1920,m.offsetX(),1e-8);}
 @Test void rejectsUnrelatedOrInvalidUniforms(){assertEquals(DepthMapping.IDENTITY,DepthMapping.checked(.5f,.5f,1920,1080,0,0,1920,1080,false));assertEquals(DepthMapping.IDENTITY,DepthMapping.checked(Float.NaN,1,1920,1080,0,0,1920,1080,false));}
 @Test void supportsCustomResolutionJitterSpace(){var m=DepthMapping.checked(.5f,.5f,960,540,1f/960,1f/540,1920,1080,true);assertEquals(.5f/1920,m.offsetX(),1e-8);}
 @Test void rejectsInvalidJitterWithoutDroppingValidScale(){var m=DepthMapping.checked(.5f,.5f,960,540,Float.NaN,1,1920,1080,false);assertEquals(new DepthMapping(.5f,.5f,0,0),m);}
}
