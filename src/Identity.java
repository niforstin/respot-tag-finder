package app.tagfinder.ap864097;
import java.util.Locale;

final class Identity {
    private static String hex(String input) {
        return input.trim().toUpperCase(Locale.ROOT).replaceAll("[ :‒–-]", "");
    }
    private static String address(String digits){
        if(!digits.matches("[A-F0-9]{12}") || digits.equals("000000000000") || digits.equals("FFFFFFFFFFFF"))return null;
        return digits.replaceAll("(..)(?!$)", "$1:");
    }
    // CRC-8 checks for entry errors only. The printed code does not establish ownership.
    static String code(String addr) {
        String d=hex(addr);
        if(address(d)==null)throw new IllegalArgumentException();
        int crc=0;
        for(int i=0;i<12;i+=2){
            crc ^= Integer.parseInt(d.substring(i,i+2),16);
            for(int j=0;j<8;j++)crc=((crc<<1)^((crc&128)==0?0:7))&255;
        }
        return d.substring(0,4)+"-"+d.substring(4,8)+"-"+d.substring(8,12)+"-"+String.format(Locale.ROOT,"%02X",crc);
    }
    static String decode(String input){
        String d=hex(input);
        if(!d.matches("[A-F0-9]{14}"))return null;
        String a=address(d.substring(0,12));
        return a!=null && d.equals(hex(code(a)))?a:null;
    }
    static boolean matches(String addr,boolean ffe0,byte[] payload){
        if(!ffe0||payload==null||payload.length<7)return false;
        String d=hex(addr);
        if(address(d)==null)return false;
        for(int i=0;i<6;i++)if(Integer.parseInt(d.substring(2*i,2*i+2),16)!=(payload[i]&255))return false;
        return true;
    }
}
