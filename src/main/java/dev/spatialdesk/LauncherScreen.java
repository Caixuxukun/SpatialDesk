package dev.spatialdesk;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.*;

/** Lightweight glass-style launcher. The game's own EditBox handles SDL/IME focus. */
public final class LauncherScreen extends Screen {
    private final SpatialDesk desk=SpatialDesk.INSTANCE;
    private final List<Hit> hits=new ArrayList<>();
    private EditBox search;
    private int tab,page,ticks;
    private Panel rebind;
    private final AppIcons icons=new AppIcons();
    private int x,y,w,h;
    private record Hit(int x,int y,int w,int h,Runnable action) { boolean contains(double px,double py) {return px>=x && py>=y && px<x+w && py<y+h;} }
    public LauncherScreen() { this(false); }
    public LauncherScreen(boolean panels) { super(Component.literal("SpatialDesk"));if(panels)tab=2; }
    @Override protected void init() {
        w=Math.min(620,width-90);h=Math.min(410,height-24); x=(width-w)/2+18;y=(height-h)/2;
        int sw=Math.min(260,w-110);
        search=addRenderableWidget(new EditBox(font,x+Math.max(0,(w-sw-110)/2)+12,y+14,sw-24,18,Component.literal("搜索应用或窗口")));
        search.setBordered(false);
        search.setHint(Component.literal("搜索应用、桌面窗口或空间面板…"));
        search.setMaxLength(100);search.setResponder(s -> page=0);
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void removed() { icons.close(); super.removed(); }
    @Override public void tick() { if(++ticks%40==0 && tab==1) desk.refreshWindows(); }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float delta) {}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta) {
        hits.clear();
        g.fillGradient(0,0,width,height,0x08000000,0x35000000);
        int sw=Math.min(260,w-110);
        GlassPaint.pill(g,x+Math.max(0,(w-sw-110)/2),y+7,sw,29,15,false);
        button(g,"刷新",x+w-80,y+11,42,23,desk::refresh,mx,my);
        button(g,"×",x+w-30,y+11,24,23,this::onClose,mx,my);
        String[] tabs={"应用启动器","桌面窗口","空间面板"};
        int navX=x-48,navY=y+h/2-58;
        GlassPaint.pill(g,navX,navY,34,116,17,false);
        for(int i=0;i<3;i++) {
            final int t=i; int ty=navY+7+i*35;
            boolean over=mx>=navX && mx<navX+34 && my>=ty && my<ty+29;
            if(tab==i||over)GlassPaint.pill(g,navX+3,ty,28,28,14,true);
            navIcon(g,navX+10,ty+7,i);
            if(over)g.setTooltipForNextFrame(Component.literal(tabs[i]),mx,my);
            hits.add(new Hit(navX,ty,34,29,()->{tab=t;page=0;rebind=null;search.setValue("");if(tab==1)desk.refreshWindows();}));
        }
        int top=y+52, bottom=y+h-36;
        String query=search.getValue().toLowerCase(Locale.ROOT);
        if(tab==0) renderApps(g,mx,my,top,bottom,query);
        if(tab==1) renderWindows(g,mx,my,top,bottom,query);
        if(tab==2) renderPanels(g,mx,my,top,bottom,query);
        String status=rebind!=null ? "请选择窗口，重新绑定到："+rebind.title : desk.message;
        g.centeredText(font,font.plainSubstrByWidth(status==null?"":status,w-42),x+w/2,y+h-14,0xffd9e2e9);
        super.extractRenderState(g,mx,my,delta);
    }
    private void renderApps(GuiGraphicsExtractor g,int mx,int my,int top,int bottom,String query) {
        var items=desk.apps.stream().filter(a->a.name().toLowerCase(Locale.ROOT).contains(query)).toList();
        int count=13;
        page=Math.clamp(page,0,Math.max(0,(items.size()-1)/count));
        int cell=Math.min(112,(w-12)/5),rowHeight=(bottom-top-24)/3;
        int radius=Math.max(12,Math.min(32,(rowHeight-22)/2));
        int[] colors={0xff9bc9fa,0xffbcaff2,0xffa4dfd1,0xffffc6a9,0xffe2b4d5};
        for(int i=0;i<count && page*count+i<items.size();i++) {
            int row=i<4?0:i<9?1:2, col=i-(row==0?0:row==1?4:9), cols=row==1?5:4;
            var app=items.get(page*count+i);int cx=x+w/2+(2*col-cols+1)*cell/2,cy=top+row*rowHeight+radius+3;
            boolean hover=Math.hypot(mx-cx,my-cy)<=radius+6;
            int r=radius+(hover?2:0);
            GlassPaint.pill(g,cx-r-2,cy-r-2,r*2+4,r*2+4,r+2,hover);
            circle(g,cx,cy,r,0xffd9e3ec);
            var icon=icons.get(app);
            if(icon!=null) {
                int size=(int)(r*1.42);
                g.blit(icon,cx-size/2,cy-size/2,cx-size/2+size,cy-size/2+size,0f,1f,0f,1f);
            } else {
            circle(g,cx,cy,r-1,colors[Math.floorMod(app.name().hashCode(),colors.length)]);
            String initial=app.name().isEmpty()?"?":app.name().substring(0,app.name().offsetByCodePoints(0,1)).toUpperCase(Locale.ROOT);
            g.centeredText(font,initial,cx,cy-4,0xff27384d);
            }
            g.centeredText(font,font.plainSubstrByWidth(app.name(),cell-8),cx,cy+radius+9,0xfff4f7fb);
            hits.add(new Hit(cx-radius-4,cy-radius-4,radius*2+8,radius*2+25,()->{desk.launch(app);tab=2;page=0;search.setValue("");}));
        }
        if(items.isEmpty())g.text(font,desk.loading?"正在读取开始菜单…":"没有匹配的应用",x+25,top+18,0xffd0ddeb,false);
        pager(g,mx,my,bottom,items.size(),count);
    }
    private void renderWindows(GuiGraphicsExtractor g,int mx,int my,int top,int bottom,String query) {
        var items=desk.windows.stream().filter(a->a.title().toLowerCase(Locale.ROOT).contains(query)).toList();
        int count=Math.max(1,(bottom-top-23)/39);page=Math.clamp(page,0,Math.max(0,(items.size()-1)/count));
        for(int i=0;i<count && page*count+i<items.size();i++) {
            var window=items.get(page*count+i);int yy=top+i*39;
            GlassPaint.pill(g,x+20,yy,w-40,34,12,false);
            g.text(font,font.plainSubstrByWidth(window.title(),w-145),x+30,yy+7,0xffedf5ff,false);
            g.text(font,"桌面窗口",x+30,yy+20,0xff91b1c7,false);
            button(g,rebind==null?"放入世界":"绑定",x+w-92,yy+7,62,22,()->{desk.bind(window,rebind);rebind=null;tab=2;page=0;search.setValue("");},mx,my);
        }
        if(items.isEmpty())g.text(font,"没有匹配的窗口。请打开应用并保持窗口未最小化。",x+25,top+18,0xffd0ddeb,false);
        pager(g,mx,my,bottom,items.size(),count);
    }
    private void renderPanels(GuiGraphicsExtractor g,int mx,int my,int top,int bottom,String query) {
        var items=desk.panels.stream().filter(p->p.title.toLowerCase(Locale.ROOT).contains(query)).toList();
        int count=Math.max(1,(bottom-top-23)/62);page=Math.clamp(page,0,Math.max(0,(items.size()-1)/count));
        for(int i=0;i<count && page*count+i<items.size();i++) {
            Panel p=items.get(page*count+i);int yy=top+i*62;
            GlassPaint.pill(g,x+20,yy,w-40,56,14,false);
            g.text(font,font.plainSubstrByWidth(p.title,w-65),x+30,yy+7,0xffedf5ff,false);
            String location=String.format(Locale.ROOT,"%.1f, %.1f, %.1f · %.1fm",p.position.x,p.position.y,p.position.z,p.width);
            g.text(font,location,x+30,yy+21,0xff91b1c7,false);
            int bx=x+28;
            button(g,"取回",bx,yy+35,48,17,()->desk.bringHere(p),mx,my);
            button(g,"重新绑定",bx+54,yy+35,65,17,()->{rebind=p;tab=1;page=0;search.setValue("");desk.refreshWindows();},mx,my);
            button(g,"显示器尺寸",bx+125,yy+35,82,17,()->net.minecraft.client.Minecraft.getInstance().gui.setScreen(new DisplaySettingsScreen(p)),mx,my);
        }
        if(items.isEmpty())g.text(font,"选择“桌面窗口”，把真实窗口放进你的世界。",x+25,top+18,0xffd0ddeb,false);
        pager(g,mx,my,bottom,items.size(),count);
    }
    private void pager(GuiGraphicsExtractor g,int mx,int my,int bottom,int total,int count) {
        int pages=Math.max(1,(total+count-1)/count);
        int shown=Math.min(7,pages),first=Math.clamp(page-3,0,pages-shown);
        int center=x+w/2;
        for(int i=0;i<shown;i++) {
            int target=first+i,cx=center+(2*i-shown+1)*7;
            circle(g,cx,bottom-10,target==page?3:2,target==page?0xfff8fbff:0x77ffffff);
            hits.add(new Hit(cx-6,bottom-17,12,14,()->page=target));
        }
        if(pages>1) {
            button(g,"‹",center-85,bottom-21,23,23,()->page=Math.max(0,page-1),mx,my);
            button(g,"›",center+62,bottom-21,23,23,()->page=Math.min(pages-1,page+1),mx,my);
        }
    }
    private void button(GuiGraphicsExtractor g,String text,int bx,int by,int bw,int bh,Runnable action,int mx,int my) {
        Hit hit=new Hit(bx,by,bw,bh,action);hits.add(hit);
        GlassPaint.pill(g,bx,by,bw,bh,bh/2,hit.contains(mx,my));
        g.centeredText(font,text,bx+bw/2,by+(bh-8)/2,0xfff1f7ff);
    }
    static void circle(GuiGraphicsExtractor g,int cx,int cy,int r,int color) {
        for(int dy=-r;dy<=r;dy++) {int half=(int)Math.sqrt(r*r-dy*dy);g.fill(cx-half,cy+dy,cx+half+1,cy+dy+1,color);}
    }
    private static void navIcon(GuiGraphicsExtractor g,int x,int y,int index) {
        if(index==0)for(int a=0;a<3;a++)for(int b=0;b<3;b++)g.fill(x+a*5,y+b*5,x+a*5+3,y+b*5+3,0xfff4f6fa);
        if(index==1){g.outline(x,y+3,12,10,0xfff4f6fa);g.horizontalLine(x+4,x+15,y,0xfff4f6fa);g.verticalLine(x+15,y,y+9,0xfff4f6fa);}
        if(index==2){g.outline(x,y,14,10,0xfff4f6fa);g.fill(x+6,y+10,x+8,y+13,0xfff4f6fa);g.horizontalLine(x+3,x+11,y+14,0xfff4f6fa);}
    }
    static void round(GuiGraphicsExtractor g,int x,int y,int w,int h,int r,int color) {
        r=Math.min(r,Math.min(w,h)/2);
        g.fill(x+r,y,x+w-r,y+h,color);g.fill(x,y+r,x+r,y+h-r,color);g.fill(x+w-r,y+r,x+w,y+h-r,color);
        for(int dy=0;dy<r;dy++) {int dx=(int)Math.ceil(r-Math.sqrt(r*r-(r-dy-0.5)*(r-dy-0.5)));g.fill(x+dx,y+dy,x+r,y+dy+1,color);g.fill(x+w-r,y+dy,x+w-dx,y+dy+1,color);g.fill(x+dx,y+h-dy-1,x+r,y+h-dy,color);g.fill(x+w-r,y+h-dy-1,x+w-dx,y+h-dy,color);}
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick) {
        if(event.button()==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
            for(Hit hit:List.copyOf(hits))if(hit.contains(event.x(),event.y())) { hit.action.run();return true; }
        }
        return super.mouseClicked(event,doubleClick);
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {page=Math.max(0,page+(vertical<0?1:-1));return true;}
}
