package app.tagfinder.ap864097;

/** Per-tag state machine. All intervals use elapsed time, not the wall clock. */
final class WatchState {
    enum Phase { STARTING, CONNECTED, CHECKING, MISSING, STOPPED }
    enum Event { NONE, FIRST, RETURNED, LOST, FAILED }
    static final long INITIAL_LIMIT = 50000;
    private final long began, grace;
    private long since, disconnectedAt;
    private int failures;
    private Phase phase=Phase.STARTING;

    WatchState(long now,int seconds){
        began=now;
        grace=validDelay(seconds)*1000L;
    }
    static int validDelay(int delay){return delay==10||delay==45 ? delay:20;}
    Phase phase(){return phase;}
    boolean connected(){return phase==Phase.CONNECTED;}
    long since(){return since;}
    long due(){
        if(phase==Phase.STARTING)return began+INITIAL_LIMIT;
        if(phase==Phase.CHECKING)return disconnectedAt+grace;
        return Long.MAX_VALUE;
    }
    Event up(long now){
        if(phase==Phase.STOPPED||connected())return Event.NONE;
        Event event=phase==Phase.MISSING?Event.RETURNED:phase==Phase.STARTING?Event.FIRST:Event.NONE;
        since=now;failures=0;phase=Phase.CONNECTED;
        return event;
    }
    void down(long now){
        if(phase==Phase.STOPPED)return;
        if(connected()){disconnectedAt=now;phase=Phase.CHECKING;}
        failures++;
    }
    long retryDelay(){
        if(failures<=1)return 800;
        if(phase==Phase.STARTING||phase==Phase.CHECKING)return 1800;
        return Math.min(60000L,3000L << Math.min(5,failures-2));
    }
    Event tick(long now){
        if(now<due())return Event.NONE;
        if(phase==Phase.STARTING){stop();return Event.FAILED;}
        if(phase==Phase.CHECKING){phase=Phase.MISSING;return Event.LOST;}
        return Event.NONE;
    }
    void stop(){phase=Phase.STOPPED;}
}
