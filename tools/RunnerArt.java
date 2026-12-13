import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Native pose authoring for the large green runner. Frames are generated independently
 * from joint positions in a 32 by 36 canvas. No source bitmap is sampled. */
public final class RunnerArt {
    static Graphics2D g;
    static final int D=4;
    static final int[] skin={0xb5d66e,0x629c36,0x3a722a,0x174c31,0x07241c};
    static final int[] shade={0x72c549,0x47ae28,0x198321,0x055421,0x032715};
    static void oval(double x,double y,double w,double h,int[] palette) {
        var ellipse=new Ellipse2D.Double(x-w,y-h,w*2,h*2);
        var colors=new Color[5];
        for(int i=0;i<5;i++) colors[i]=new Color(palette[i]);
        g.setPaint(new RadialGradientPaint(new Point2D.Double(x-w*.35,y-h*.52),1.55f,
            new Point2D.Double(x-w*.35,y-h*.52),new float[]{0,.19f,.44f,.74f,1},colors,
            MultipleGradientPaint.CycleMethod.NO_CYCLE,MultipleGradientPaint.ColorSpaceType.SRGB,
            new AffineTransform(w,0,0,h,x*(1-w)+w*.35*(w-1),y*(1-h)+h*.52*(h-1))));
        g.fill(ellipse);
    }
    static void stroke(Shape path,double size,int color) {
        g.setStroke(new BasicStroke((float)size,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.setColor(new Color(color));
        g.draw(path);
    }
    static void limb(double x,double y,double a,double b,double u,double v,boolean lit) {
        Shape joint=new QuadCurve2D.Double(x,y,a,b,u,v);
        stroke(joint,3.1,0x052f14);
        stroke(joint,2.65,lit?0x118327:0x075519);
        stroke(new QuadCurve2D.Double(x-.4,y-.46,a-.4,b-.46,u-.4,v-.46),1.07,lit?0x56ca33:0x229a26);
    }
    static void fang(double x,double y,double dx,double dy,double width,int tone) {
        var p=new Path2D.Double();
        p.moveTo(x-width,y); p.lineTo(x+dx,y+dy); p.lineTo(x+width,y); p.closePath();
        stroke(p,.5,0x10231b);
        g.setColor(new Color(tone));g.fill(p);
        stroke(new Line2D.Double(x-width*.6,y,x+dx*.7,y+dy*.7),.22,0xf0dfb5);
    }
    static void eye(double x,double y,double sign){
        var transform=g.getTransform();
        g.rotate(-sign*.35,x,y);
        oval(x,y,2.08,1.28,new int[]{0x783014,0x40200a,0x170f08,0x05160d,0x03160d});
        oval(x,y,1.45,.61,new int[]{0xffffad,0xffdc42,0xfea011,0xe24b00,0xb52b00});
        stroke(new Line2D.Double(x,y-.42,x,y+.42),.37,0x150e06);
        stroke(new QuadCurve2D.Double(x-2,y-.55,x,y-1.53,x+2,y-.65),.56,0x96af54);
        g.setTransform(transform);
    }
    static void pose(int frame) {
        int facing=frame/8;
        double a=(frame%8)*Math.PI/4;
        double step=Math.sin(a-Math.PI*.25),lift=Math.cos(a-Math.PI*.25);
        boolean side=facing==0 || facing==2, back=facing==3;
        double bob=-.9*Math.cos(a*2-.65);
        double x=side ? 17 : back ? 15+.24*step : 16.7-1.04*step;
        double y=(facing==1?19.8:back?16.48:17.85)+bob;
        if(facing==2){g.translate(32,0);g.scale(-1,1);}
        for(int s:new int[]{-1,1}) {
            double stride=step*s;
            double foot=x+(side?stride*8.4-1:s*3.4);
            double sole=29.3-3.55*Math.max(0,lift*s)+(side?0:(back?-1:1)*stride);
            limb(x+s*1.7,y+3,x+(side?4.6:s*4),y+6.7,foot,sole-1,s==1);
            oval(foot+(side?.85:0),sole,side?2.54:1.94,1.37,s==1?skin:shade);
        }
        if(side) {
            limb(x+2,y,x+3,y+6,x+5+step*3,y+3,false);
            oval(x+5+step*3,y+3,1.85,2,shade);
        }
        oval(x,y+1,side?5.6:6.1,7.55,skin);
        oval(x+(side?1.3:0),y+2.6,side?4.6:5.6,5.65,skin);
        for(int j=0;j<4;j++) {
            double sy=y+5-j*2.03;
            oval(x,sy,5.36-j*.17,2.16,shade);
            stroke(new QuadCurve2D.Double(x-4.5,sy,x,sy+2.6,x+4.5,sy),.36,0x789949);
        }
        for(int s:new int[]{-1,1}) {
            double top=side?2.1+lift*s:back?2.2:9.4+bob*.6;
            fang(x+s*3.6,y-6,s*(side?1.2:3.1),top-y+6,side?1.05:1.64,0x998760);
        }
        oval(x+(side?1.2:0),y-4.05,6.37,4.54,skin);
        if(!back) {
            double mid=x+(side?2.8:0);
            oval(mid,y+.55,side?3.88:4.43,2.51,new int[]{0x672828,0x461515,0x2c1212,0x170a09,0x100d07});
            for(int j=-2;j<=2;j++) fang(mid+j*1.45,y-.68,0,Math.abs(j)==2?2.63:1.06,.55,0xe0c995);
            for(int s:new int[]{-1,1}) fang(mid+s*1.98,y+2.34,s*.28,-1.55,.53,0xbaa77d);
            if(side) eye(x+4.18,y-4.1,1);
            else for(int s:new int[]{-1,1}) eye(x+s*2.7,y-4.1,s);
        }
        for(int j=0;j<3;j++) {
            double u=x+(side?-1.5:0);
            oval(u,y-7+j*1.45,1.58-j*.31,1.03,shade);
        }
        for(int s:new int[]{-1,1}) {
            if(side && s==1) continue;
            double hand=x+(side?-2-step*4.85:s*6.5);
            double hy=y+4.7-(side?2.2*step:s*lift*2.4);
            limb(x+(side?-3:s*4.3),y-.12,x+(side?-7.7:s*8.9),y+3.3,hand,hy,true);
            oval(hand,hy,1.94,2.19,skin);
            for(int j=-1;j<=1;j++) fang(hand+j*1.13,hy+.86,.34,1.86,.49,0xbfa579);
        }
    }
    public static void main(String[] args) throws Exception {
        var sheet=new BufferedImage(32*D*32,36*D,BufferedImage.TYPE_INT_ARGB);
        for(int f=0;f<32;f++) {
            g=sheet.createGraphics();
            g.scale(D,D); g.translate(f*32,0); g.clipRect(0,0,32,36);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            pose(f); g.dispose();
        }
        ImageIO.write(sheet,"png",new File(args[0]));
    }
}
