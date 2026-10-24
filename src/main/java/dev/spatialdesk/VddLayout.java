package dev.spatialdesk;
/** Non-overlapping desktop cells, independent from world-space positions. */
final class VddLayout {
 static WindowCapture.Bounds cell(int x,int y,int width,int height,int count,int index){
  if(count<1||count>4||index<0||index>=count)throw new IllegalArgumentException();
  int cols=count==1?1:2,rows=count<=2?1:2;
  int left=x+index%cols*width/cols,top=y+index/cols*height/rows;
  int right=x+(index%cols+1)*width/cols,bottom=y+(index/cols+1)*height/rows;
  return new WindowCapture.Bounds(left+8,top+8,right-left-16,bottom-top-16-32/rows);
 }
}
