package app.tagfinder.ap864097;
import java.util.*;
import static app.tagfinder.ap864097.WatchState.Event.*;
public class WatchTest {
    private static int n;
    private static void test(boolean b){n++;if(!b)throw new AssertionError("case "+n);}
    public static void main(String[] args){
        for(int delay:new int[]{10,20,45}){
            WatchState s=new WatchState(5000,delay);
            test(s.tick(54999)==NONE);s.down(54999);
            test(s.tick(55000)==FAILED);test(s.tick(99999)==NONE);test(s.up(100000)==NONE);
            s=new WatchState(0,delay);
            test(s.up(3000)==FIRST);test(s.connected());
            test(s.up(3500)==NONE&&s.since()==3000);
            s.down(4000);test(!s.connected());long due=4000+delay*1000;
            test(s.due()==due);test(s.tick(due-1)==NONE);
            test(s.up(due-1)==NONE);test(s.tick(due)==NONE);
            s.down(70000);s.down(77777);test(s.due()==70000+delay*1000);
            test(s.tick(70000+delay*1000)==LOST);test(s.tick(200000)==NONE);
            for(int i=0;i<100;i++){s.down(201000+i);test(s.retryDelay()>0&&s.retryDelay()<=60000);test(s.tick(201000+i)==NONE);}
            test(s.up(300000)==RETURNED);test(s.up(301000)==NONE);s.down(302000);s.stop();
            test(s.tick(500000)==NONE);test(!s.connected());
        }
        test(WatchState.validDelay(-1)==20);
        for(String invalid:new String[]{null,"","1,0,0,1","3,2,1,-1","NaN,2,3,4","1,Infinity,1,1","100,0,1,1","30,-190,1,1","3,x,4,0"})test(Place.decode(invalid)==null);
        Place a=new Place(48.2082,16.3738,12,100000000);
        test(a.accept(4000,3999,1000,null));
        test(!a.accept(4000,999,1000,null));
        test(!a.accept(90000,3999,1000,null));
        test(!a.accept(5000,7000,1000,null));
        test(!new Place(48,16,600f,a.time+1000).accept(4000,3999,1000,a));
        test(Place.decode(a.encode()).encode().equals(a.encode()));
        Locale.setDefault(Locale.GERMAN);
        test(a.coordinates().equals("48.208200,16.373800"));
        test(Slippy.id(3,-1,2).equals("3/7/2"));
        test(Slippy.id(2,4,0).equals("2/0/0"));
        test(Slippy.initial(48,100f)<Slippy.initial(48,4f));
        test(Math.abs(Slippy.offset(Slippy.x(-179),Slippy.x(179))-2/360.0)<1e-8);
        for(int lat=-85;lat<=85;lat++)test(Math.abs(Slippy.lat(Slippy.y(lat))-lat)<1e-7);
        System.out.println("PASS "+n+" watch and last-position assertions");
    }
}
