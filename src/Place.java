package app.tagfinder.ap864097;
import java.util.Locale;

/** One local fix of the PHONE while this specific tag was connected. */
final class Place {
    final double lat,lon;
    final float accuracy;
    final long time;
    Place(double lat,double lon,float accuracy,long time){
        this.lat=lat;this.lon=lon;this.accuracy=accuracy;this.time=time;
    }
    boolean valid(){
        return Math.abs(lat)<=90&&Math.abs(lon)<=180&&accuracy>0&&accuracy<=100000&&time>0;
    }
    boolean accept(long elapsed,long measured,long since,Place previous){
        if(!valid()||measured<since||measured>elapsed+1000||elapsed-measured>60000)return false;
        if(previous==null)return true;
        if(time==previous.time)return accuracy<previous.accuracy;
        // Allow a wall-clock correction, while rejecting older fixes within this subscription.
        if(time<previous.time&&previous.time-time<60000)return false;
        if(time>=previous.time&&time-previous.time<30000&&accuracy>Math.max(100,previous.accuracy*3))return false;
        return true;
    }
    String coordinates(){return String.format(Locale.ROOT,"%.6f,%.6f",lat,lon);}
    String encode(){return lat+","+lon+","+accuracy+","+time;}
    static Place decode(String encoded){
        if(encoded==null)return null;
        String[] parts=encoded.split(",");
        if(parts.length!=4)return null;
        try{
            Place p=new Place(Double.parseDouble(parts[0]),Double.parseDouble(parts[1]),Float.parseFloat(parts[2]),Long.parseLong(parts[3]));
            return p.valid()?p:null;
        }catch(NumberFormatException e){return null;}
    }
}
