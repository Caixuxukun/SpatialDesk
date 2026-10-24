package dev.spatialdesk;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InteractionTest {
 @Test void relativeDragDoesNotSnapToFourBlocksAndTracksPlayerTranslation(){
  var p=new Panel("test","world",new Vec3(0,0,12),180);p.aspect=984f/664;
  Vec3 grabbed=p.position.add(p.up().scale(-p.height()/2+22*p.width/984));
  Vec3 look=grabbed.normalize();var anchor=DragAnchor.at(p,Vec3.ZERO,look);
  assertEquals(p.position.x,anchor.position(p,Vec3.ZERO,look).x,1e-6);
  assertEquals(p.position.y,anchor.position(p,Vec3.ZERO,look).y,1e-6);
  assertEquals(12,anchor.position(p,Vec3.ZERO,look).z,1e-6);
  Vec3 delta=new Vec3(3,2,-1),moved=anchor.position(p,delta,look);
  assertEquals(p.position.add(delta).x,moved.x,1e-6);
  assertEquals(p.position.add(delta).y,moved.y,1e-6);
  assertEquals(p.position.add(delta).z,moved.z,1e-6);
  p.face(90,30);
  Vec3 newLook=p.normal().scale(-1),center=anchor.position(p,delta,newLook);
  Vec3 grab=center.add(p.right().scale(anchor.xFraction()*p.width)).add(p.up().scale(anchor.yFraction()*p.height()));
  assertEquals(anchor.distance(),grab.distanceTo(delta),1e-6);
  assertEquals(1,grab.subtract(delta).normalize().dot(newLook),1e-6);
 }
 @Test void bulkUploadPreservesAllColorChannelsAndTransparency(){
  assertEquals(0xff563412,Panel.argbToAbgr(0xff123456));
  assertEquals(0x00563412,Panel.argbToAbgr(0x00123456));
  assertEquals(0x80563412,Panel.argbToAbgr(0x80123456));
 }
 @Test void footerSeparatesDragCloseAndApplicationAtAnyTilt(){
  var p=new Panel("test","world",new Vec3(1,2,4),0);p.face(125,-55);p.aspect=984f/664;
  for(double[] sample:new double[][]{{492,642,1},{380,642,2},{600,642,0},{492,310,0}}){
   Vec3 at=p.position.add(p.right().scale((sample[0]/984-.5)*p.width))
     .add(p.up().scale((.5-sample[1]/664)*p.height()));
   Vec3 origin=at.add(p.normal().scale(4)),direction=p.normal().scale(-1);
   assertEquals((int)sample[2],p.control(origin,direction));
   if(sample[1]>620)assertNull(p.contentPoint(origin,direction));
  }
 }
 @Test void facesPlayerAtEveryYawAndPitchIncludingPoles(){
  for(float yaw:new float[]{0,45,90,180,-135}) for(float pitch:new float[]{-90,-75,-30,0,30,75,90}){
   double a=Math.toRadians(yaw),b=Math.toRadians(pitch);
   Vec3 look=new Vec3(-Math.sin(a)*Math.cos(b),-Math.sin(b),Math.cos(a)*Math.cos(b));
   var p=new Panel("test","world",look.scale(4),0);p.face(yaw,pitch);
   assertEquals(-1,p.normal().dot(look),1e-6);
   assertEquals(0,p.right().dot(p.up()),1e-6);
   assertEquals(1,p.up().length(),1e-6);
   assertEquals(4,p.hit(Vec3.ZERO,look),1e-6);
  }
 }
 @Test void pitchedRayMapsToSourceAndRejectsGlass(){
  var p=new Panel("test","world",new Vec3(0,0,4),0);p.face(34,65);p.aspect=984f/664;
  for(double[] uv:new double[][]{{0.05,0.05},{0.5,0.5},{0.95,0.95}}){
   double x=(12+960*uv[0])/984-.5,y=.5-(68+540*uv[1])/664;
   Vec3 at=p.position.add(p.right().scale(x*p.width)).add(p.up().scale(y*p.height()));
   Vec3 eye=at.add(p.normal().scale(4));
   assertArrayEquals(uv,p.contentPoint(eye,p.normal().scale(-1)),1e-6);
  }
  Vec3 header=p.position.add(p.up().scale(p.height()*(.5-30.0/664)));
  assertNull(p.contentPoint(header.add(p.normal().scale(4)),p.normal().scale(-1)));
 }
}
