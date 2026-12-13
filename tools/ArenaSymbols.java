import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Row zero follows the sixteen reward records. Row one contains two
 * eight-frame animation strips sharing an identical orb and ground pivot. */
public final class ArenaSymbols {
    static Graphics2D g;
    static final int[] ink={0xff8233,0xffcb58,0x52ebff,0x9ed4ff,0x72ffba,
        0xff6875,0xf29459,0xff6371,0x6cfcf2,0xd6a1ff,0xffb13a,0xbcb2ff};
    static Color c(int n){return new Color(n);}
    static void fill(Shape p,int color){g.setColor(c(color));g.fill(p);}
    static void stroke(Shape p,int color,float w){
        g.setStroke(new BasicStroke(w,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.setColor(c(color));g.draw(p);
    }
    static Shape dot(int x,int y,int r){return new Ellipse2D.Float(x-r,y-r,r*2,r*2);}
    static Path2D line(int... xy){
        var p=new Path2D.Float();p.moveTo(xy[0],xy[1]);
        for(int i=2;i<xy.length;i+=2)p.lineTo(xy[i],xy[i+1]);
        return p;
    }
    static void orb(int frame,boolean remote){
        int accent=remote?0x4ce4ff:0xff9623;
        double phase=frame*Math.PI/4;
        var core=dot(64,72,49);
        var tail=new CubicCurve2D.Float(77,28,78,5,92,24,98,12);
        stroke(tail,0x141625,10);stroke(tail,0xd6ad66,5);
        fill(new RoundRectangle2D.Float(60,16,27,21,7,7),0x191e25);
        stroke(line(64,21,83,21),0xe1bc73,5);
        g.setPaint(new RadialGradientPaint(46,48,78,new float[]{0,.23f,.55f,.84f,1},
            new Color[]{c(0x899cad),c(0x384457),c(0x141927),c(0x080d15),c(0x48435a)}));
        g.fill(core);stroke(core,0x040913,4);
        stroke(new Arc2D.Float(19,27,90,90,57,101,Arc2D.OPEN),0x97bad6,2);
        stroke(new Arc2D.Float(20,28,88,88,235,84,Arc2D.OPEN),0x83613f,2);
        stroke(new Arc2D.Float(30,37,55,49,103,48,Arc2D.OPEN),0xf2f8ff,6);
        int hot=(int)(7+2*Math.cos(phase));
        g.setPaint(new RadialGradientPaint(99,13,24,new float[]{0,.3f,1},
            new Color[]{Color.WHITE,c(accent),new Color(accent&0xffffff,true)}));
        g.fill(dot(99,13,24));
        fill(dot(99,13,hot),accent);fill(dot(99,13,4),0xffffe9);
        if(remote){
            stroke(new Arc2D.Float(52,73,24,21,40,100,Arc2D.OPEN),accent,4);
            fill(dot(64,85,4),accent);
        }
    }
    static void badge(int i){
        int tone=i<12?ink[i]:0xffdf72;
        var plate=new RoundRectangle2D.Float(7,7,114,114,34,34);
        g.setPaint(new GradientPaint(0,7,c(0x435267),0,110,c(0x09101b)));
        g.fill(plate);stroke(plate,0x08111c,7);
        stroke(new RoundRectangle2D.Float(12,12,104,104,25,25),tone,4);
        stroke(line(33,18,86,18),0xb8cddd,2);
        switch(i){
            case 0,10 -> {
                var fire=new Path2D.Float();fire.moveTo(64,99);fire.curveTo(27,99,23,64,48,45);
                fire.quadTo(44,60,53,63);fire.quadTo(70,48,60,25);
                fire.quadTo(83,36,82,59);fire.lineTo(91,48);fire.curveTo(109,80,89,99,64,99);
                fill(fire,0xff6330);fill(line(48,89,54,64,61,74,70,51,80,80,72,97,58,98),0xffec83);
                if(i==10){stroke(line(27,69,98,69),0xffefab,8);stroke(line(64,34,64,100),0xffefab,8);}
            }
            case 1,7 -> {
                var t=g.getTransform();g.translate(21,28);g.scale(.56,.56);orb(0,false);g.setTransform(t);
                if(i==1){stroke(line(76,48,102,48),tone,9);stroke(line(89,35,89,61),tone,9);}
                else {stroke(new Arc2D.Float(30,31,68,69,28,132,Arc2D.OPEN),tone,7);
                    fill(line(80,48,98,29,100,55),tone);stroke(line(32,81,45,98,61,92),tone,7);}
            }
            case 2 -> {
                fill(new RoundRectangle2D.Float(43,57,42,46,10,10),tone);
                fill(dot(64,74,9),0x092336);stroke(line(64,59,64,49),tone,7);
                for(int r=14;r<=27;r+=13)stroke(new Arc2D.Float(64-r,54-r,2*r,2*r,42,96,Arc2D.OPEN),tone,7);
            }
            case 3 -> {
                fill(line(36,30,63,31,59,61,84,73,85,87,32,87),tone);
                stroke(line(32,94,82,94),0xffffef,6);stroke(line(72,42,94,42,86,33),tone,6);
                stroke(line(94,42,86,51),tone,6);
            }
            case 4,8 -> {
                int n=i==4?2:3;
                for(int j=0;j<n;j++){int x= i==4?34+j*33:25+j*26;
                    stroke(line(x,39,x+20,64,x,89),tone,11);}
            }
            case 5 -> {
                stroke(line(95,46,33,46,46,31),tone,10);stroke(line(33,46,46,59),tone,9);
                stroke(line(33,82,95,82,82,97),tone,10);stroke(line(95,82,82,69),tone,9);
            }
            case 6 -> {
                stroke(line(39,35,89,35,42,93,86,93,39,35),tone,8);
                fill(line(47,88,64,72,80,88),0xffee9b);
            }
            case 9 -> {
                for(int x:new int[]{45,69})stroke(line(x,32,x,97),tone,9);
                stroke(line(28,64,100,64,84,49),0xfff6ff,8);stroke(line(100,64,84,79),0xfff6ff,8);
            }
            case 11 -> {
                var ghost=new Path2D.Float();ghost.moveTo(33,98);ghost.lineTo(33,59);
                ghost.curveTo(33,16,95,16,95,59);ghost.lineTo(95,98);ghost.lineTo(80,86);
                ghost.lineTo(65,98);ghost.lineTo(49,86);
                fill(ghost,tone);fill(dot(53,60,6),0x141529);fill(dot(76,60,6),0x141529);
            }
            default -> {
                g.setFont(new Font(Font.SANS_SERIF,Font.BOLD,76));
                String letter="LIFE".substring(i-12,i-11);
                g.setColor(c(tone));g.drawString(letter,64-g.getFontMetrics().stringWidth(letter)/2,92);
            }
        }
    }
    public static void main(String[] args)throws Exception{
        var sheet=new BufferedImage(2048,256,BufferedImage.TYPE_INT_ARGB);
        for(int i=0;i<32;i++){
            g=sheet.createGraphics();g.translate(i%16*128,i/16*128);g.clipRect(0,0,128,128);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            if(i<16)badge(i);else orb(i%8,i>=24);
            g.dispose();
        }
        ImageIO.write(sheet,"png",new File(args[0]));
    }
}
