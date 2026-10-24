package dev.spatialdesk;
/** Pixel dimensions, independent from the panel's width in world units. */
record DisplaySize(int width,int height) {
 DisplaySize {
  if(width<640||height<480||width>3840||height>2160||(long)width*height>8_294_400L)
   throw new IllegalArgumentException("宽度 640–3840，高度 480–2160");
 }
 static final DisplaySize DEFAULT=new DisplaySize(1280,720);
}
