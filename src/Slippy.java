package app.tagfinder.ap864097;

/** Web Mercator with wrapping in longitude only. Units are fractions of the world. */
final class Slippy {
    static final double MAX=85.0511287798066, CIRCUMFERENCE=40075016.68557849;
    static double clamp(double value,double low,double high){return Math.max(low,Math.min(value,high));}
    static double x(double lon){return wrap((lon+180)/360);}
    static double y(double lat){
        double r=Math.toRadians(clamp(lat,-MAX,MAX));
        return clamp((1-Math.log(Math.tan(Math.PI/4+r/2))/Math.PI)/2,0,1);
    }
    static double lat(double y){return Math.toDegrees(Math.atan(Math.sinh(Math.PI*(1-2*y))));}
    static double wrap(double x){return x-Math.floor(x);}
    static double offset(double a,double b){return wrap(a-b+.5)-.5;}
    static double metres(double latitude,double worldPixels){
        return CIRCUMFERENCE*Math.cos(Math.toRadians(clamp(latitude,-MAX,MAX)))/worldPixels;
    }
    static int initial(double latitude,float accuracy){
        double diameter=Math.max(2.0*accuracy,90);
        return (int)clamp(Math.floor(Math.log(metres(latitude,1)*.86/diameter)/Math.log(2)),2,18);
    }
    static int tile(int n,int span){return ((n%span)+span)%span;}
    static String id(int z,int x,int y){return z+"/"+tile(x,1<<z)+"/"+y;}
}
