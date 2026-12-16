package app.tagfinder.ap864097;
import java.io.*;
import java.util.*;

final class IdentityTest {
    private static void test(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args) throws Exception {
        BufferedReader in=new BufferedReader(new InputStreamReader(System.in,"UTF-8"));
        int n=0;
        Set<String> addrs=new HashSet<>();
        for(String row;(row=in.readLine())!=null;){
            String[] parts=row.split(" ");
            String addr=parts[0],hex=parts[1]; byte[] m=new byte[hex.length()/2];
            for(int i=0;i<m.length;i++)m[i]=(byte) Integer.parseInt(hex.substring(i*2,i*2+2),16);
            test(Identity.matches(addr,true,m));test(!Identity.matches(addr,false,m));
            test(!Identity.matches(addr,true,null));test(!Identity.matches(addr,true,new byte[6]));
            m[3]^=1;test(!Identity.matches(addr,true,m));addrs.add(addr);n++;
        }
        if(args.length>0){test(n==191);test(addrs.size()==2);}
        test(Identity.decode("")==null);test(Identity.decode("FFFFFFFFFFFF-CC")==null);
        test(Identity.decode("0000-0000-0000-00")==null);
        Random random=new Random(8);
        for(int i=0;i<1000;i++){
            String a=String.format(Locale.ROOT,"%012X",random.nextLong()&0xffffffffffffL).replaceAll("(..)(?!$)", "$1:");
            String c=Identity.code(a);
            test(a.equals(Identity.decode(c.toLowerCase(Locale.ROOT))));
            test(a.equals(Identity.decode(c.replace("-",""))));
            test(a.equals(Identity.decode(c.replace("-"," "))));
            for(int j=0;j<c.length();j++)if(c.charAt(j)!='-'){
                String bad=c.substring(0,j)+(c.charAt(j)=='0'?"1":"0")+c.substring(j+1);
                test(Identity.decode(bad)==null);
            }
        }
        System.out.println("PASS "+n+" advertisements, "+addrs.size()+" devices. 1000 transfer round trips, 14000 invalid codes rejected.");
    }
}
