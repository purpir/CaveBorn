package ru.purpir.factory;

import java.util.*;

import static ru.purpir.factory.Trial.*;

/** Floor coordinates range from -5 to 5. All mutable puzzle state is visible on the floor. */
final class Board {
    static final int EMPTY=10, ON=11, OFF=12, WALL=13, GOAL=14, BOT=15, BOX=16, STORED=17,
        NORTH=18, EAST=19, SOUTH=20, WEST=21, SLASH=22, BACK=23, LASER_IN=24, TARGET=25,
        RED=26, GOLD=27, GREEN=28, BLUE=29, PURPLE=30, PLAY=31, PIPE=32, FLAG=48,
        BROKEN=49, DISC=50, CROSS=54, BOMB=55, START=56, FINISH=57, SELECT=58;
    static final int[] STEP={-11,1,11,-1};
    final int[] tiles=new int[121];
    final boolean[] goals=new boolean[121], mines=new boolean[121];
    final int[] code=new int[7], picture=new int[5];
    final ArrayList<Integer> ray=new ArrayList<>();
    final Trial type;
    private final Random rng;
    boolean won;
    String message;
    int note=-1;

    static int at(int x,int z) { return 60+x+11*z; }
    static int x(int i) { return i%11-5; }
    static int z(int i) { return i/11-5; }
    private void set(int x,int z,int id) { tiles[at(x,z)]=id; }
    private int get(int x,int z) { return tiles[at(x,z)]; }
    private void square(int radius,int id) {
        for(int x=-radius;x<=radius;x++) for(int z=-radius;z<=radius;z++) set(x,z,id);
    }
    private int find(int id) {
        for(int i=0;i<121;i++) if(tiles[i]==id) return i;
        throw new IllegalStateException(type+" missing tile "+id);
    }

    static int mask(int index, boolean diagonal) {
        int bits = 0;
        for (int i = 0; i < 9; i++) {
            int dx = Math.abs(i%3 - index%3), dz = Math.abs(i/3 - index/3);
            if (diagonal ? dx == dz && dx <= 1 : dx + dz <= 1) bits |= 1 << i;
        }
        return bits;
    }

    Board(Trial type,long seed) {
        this.type=type;
        rng=new Random(seed);
        Arrays.fill(tiles,-1);
        switch(type) {
            case FREIGHT -> {} // Physical conveyor blocks with a separate moving load.
            case SWITCHBOARD -> {
                boolean diagonal=rng.nextBoolean();
                set(0,-2,diagonal ? CROSS : SELECT);
                int bits;
                do {
                    bits=511;
                    for(int i=0;i<9;i++) if(rng.nextBoolean()) bits^=mask(i,diagonal);
                } while(Integer.bitCount(bits)>6);
                for(int i=0;i<9;i++) set(i%3-1,i/3-1,(bits&1<<i)==0 ? OFF : ON);
            }
            case FORKLIFT, ICE -> {
                square(3,EMPTY);
                set(-2,4,WEST); set(-1,4,NORTH); set(1,4,SOUTH); set(2,4,EAST);
                if(type==FORKLIFT) warehouse(); else glacier();
            }
            case LASER -> optics();
            case ECHO -> {
                for(int i=0;i<5;i++) set(i-2,0,RED+i);
                set(0,2,PLAY); set(0,-2,0);
                for(int i=0;i<code.length;i++) code[i]=rng.nextInt(5);
            }
            case SAFE, ARCHIVE -> {
                for(int i=0;i<4;i++) {
                    set(2*i-3,0,0);
                    if(type==SAFE) code[i]=rng.nextInt(6);
                    else set(2*i-3,-1,RED+i);
                }
                set(0,2,PLAY);
                if(type==SAFE) {
                    set(-2,-2,GREEN); set(-1,-2,0); set(1,-2,GOLD); set(2,-2,0);
                }
            }
            case LOOM -> {
                square(2,OFF);
                for(int i=0;i<5;i++) picture[i]=1+rng.nextInt(30);
                for(int i=0;i<5;i++) for(boolean column:new boolean[]{false,true}) {
                    int[] clues=runs(i,column,true);
                    for(int j=0;j<clues.length;j++)
                        if(column) set(i-2,-3-j,clues[clues.length-1-j]);
                        else set(-3-j,i-2,clues[clues.length-1-j]);
                }
            }
            case TOWERS -> {
                int start=rng.nextInt(3);
                for(int i=0;i<3;i++) {
                    int col=i*3-3;
                    set(col,-3,OFF);
                    set(col,2,i==(start+2)%3 ? GOAL : PLAY);
                    for(int h=0;h<4;h++) set(col,1-h,i==start ? DISC+3-h : EMPTY);
                }
            }
            case SLIDER -> {
                for(int i=0;i<9;i++) set(i%3-1,i/3-1,i==8 ? EMPTY : i+1);
                int hole=at(1,1), prev=-1;
                for(int n=0;n<100;n++) {
                    int next;
                    do next=hole+STEP[rng.nextInt(4)]; while(tiles[next]<0 || next==prev);
                    tiles[hole]=tiles[next]; tiles[next]=EMPTY; prev=hole; hole=next;
                }
                if(ordered()) { tiles[hole]=tiles[prev]; tiles[prev]=EMPTY; }
            }
            case MINES -> {
                do {
                    square(3,OFF);
                    Arrays.fill(mines,false);
                    for(int count=0;count<8;) {
                        int p=at(rng.nextInt(7)-3,rng.nextInt(7)-3);
                        if(mines[p] || Math.max(Math.abs(x(p)),Math.abs(z(p)))<=1) continue;
                        mines[p]=true; count++;
                    }
                    reveal(60);
                } while(Arrays.stream(tiles).filter(id->id==OFF).count()<16);
            }
            case CIRCUIT -> circuit();
            case SCALES -> {
                int[] totals=new int[3];
                var values=new ArrayList<>(List.of(1,2,3,4,5,6,7,8,9));
                Collections.shuffle(values,rng);
                for(int i=0;i<9;i++) {
                    set(i-4,1,i+1); set(i-4,2,RED);
                    totals[i%3]+=values.get(i);
                }
                for(int i=0;i<3;i++) {
                    int c=3*i-3;
                    set(c,-3,RED+i); number(c,-2,totals[i]); number(c,-1,i==0 ? 45 : 0);
                }
            }
            case BRIDGE -> bridge();
        }
    }

    void play(int p,boolean shift,boolean walking) {
        int id=tiles[p];
        if(id<0 || won || walking!=(type==BRIDGE)) return;
        switch(type) {
            case FREIGHT -> {}
            case SWITCHBOARD -> {
                if(id!=OFF && id!=ON) return;
                int mask=mask(x(p)+1+3*(z(p)+1),get(0,-2)==CROSS);
                for(int i=0;i<9;i++) if((mask&1<<i)!=0) {
                    int t=at(i%3-1,i/3-1);
                    tiles[t]=tiles[t]==ON ? OFF : ON;
                }
                won=Arrays.stream(tiles).noneMatch(v->v==OFF);
            }
            case FORKLIFT, ICE -> {
                if(id<NORTH || id>WEST) return;
                int from=find(BOT), step=STEP[id-NORTH];
                int dest=from+step;
                if(tiles[dest]==BOX || tiles[dest]==STORED) {
                    int beyond=dest+step;
                    if(!free(beyond)) return;
                    tiles[beyond]=goals[beyond] ? STORED : BOX;
                } else if(!free(dest)) return;
                if(type==ICE) while(free(dest+step)) dest+=step;
                tiles[from]=goals[from] ? GOAL : EMPTY;
                tiles[dest]=BOT;
                won=type==ICE ? goals[dest] : Arrays.stream(tiles).noneMatch(v->v==BOX);
            }
            case LASER -> {
                if(id==SLASH || id==BACK) tiles[p]=id==SLASH ? BACK : SLASH;
                won=trace();
            }
            case ECHO -> {
                if(id==PLAY) {
                    set(0,-2,0);
                    for(int i=-2;i<=2;i++) set(i,0,i+2+RED);
                    pulse(0);
                } else if(id>=RED && id<=PURPLE && !playing()) {
                    int index=get(0,-2);
                    note=id-RED;
                    if(note!=code[index]) { set(0,-2,0); message="retry"; }
                    else { set(0,-2,index+1); won=index+1==code.length; }
                }
            }
            case SAFE, ARCHIVE -> {
                if(z(p)==0) tiles[p]=Math.floorMod(id+(shift ? -1 : 1),type==SAFE ? 6 : 10);
                if(id==PLAY) {
                    int exact=0,other=0;
                    int[] need=new int[10], have=new int[10];
                    for(int i=0;i<4;i++) {
                        int n=get(2*i-3,0);
                        if(code[i]==n) exact++;
                        else { need[code[i]]++; have[n]++; }
                    }
                    for(int i=0;i<10;i++) other+=Math.min(need[i],have[i]);
                    if(type==SAFE) { set(-1,-2,exact); set(2,-2,other); }
                    won=exact==4;
                    if(!won) message=type==SAFE ? "guess" : "retry";
                }
            }
            case LOOM -> {
                if(Math.abs(x(p))>2 || Math.abs(z(p))>2) return;
                int mark=shift ? CROSS : ON;
                tiles[p]=id==mark ? OFF : mark;
                won=true;
                for(int i=0;i<5;i++) for(boolean col:new boolean[]{false,true})
                    won &= Arrays.equals(runs(i,col,true),runs(i,col,false));
            }
            case TOWERS -> tower(x(p));
            case SLIDER -> {
                if(id==EMPTY) return;
                for(int d:STEP) if(tiles[p+d]==EMPTY) {
                    tiles[p+d]=id; tiles[p]=EMPTY; won=ordered(); break;
                }
            }
            case MINES -> {
                if(id!=OFF && id!=FLAG) return;
                if(shift) tiles[p]=id==FLAG ? OFF : FLAG;
                else if(id!=FLAG) {
                    if(mines[p]) {
                        tiles[p]=BOMB; message="mine"; return;
                    }
                    reveal(p);
                }
                won=true;
                for(int i=0;i<121;i++) if(tiles[i]>=0 && !mines[i] && tiles[i]>8) won=false;
            }
            case CIRCUIT -> { tiles[p]=rotate(id); won=connected(); }
            case SCALES -> {
                if(z(p)<1) return;
                int pad=at(x(p),2);
                tiles[pad]=RED+Math.floorMod(tiles[pad]-RED+(shift?-1:1),3);
                won=true;
                for(int i=0;i<3;i++) {
                    int total=0,c=3*i-3;
                    for(int j=-4;j<=4;j++) if(get(j,2)==RED+i) total+=j+5;
                    number(c,-1,total);
                    won &= total==10*get(c,-2)+get(c+1,-2);
                }
            }
            case BRIDGE -> {
                if(id==START && Arrays.stream(tiles).noneMatch(v->v==BOT)) tiles[p]=BOT;
                else if(id==EMPTY || id==FINISH) {
                    for(int d:STEP) if(tiles[p+d]==BOT) {
                        if(id==FINISH && Arrays.stream(tiles).anyMatch(v->v==EMPTY)) return;
                        tiles[p+d]=BROKEN; tiles[p]=BOT; won=id==FINISH; break;
                    }
                }
            }
        }
    }

    private boolean free(int p) { return tiles[p]==EMPTY || tiles[p]==GOAL; }
    private void number(int col,int row,int value) {
        set(col,row,value/10); set(col+1,row,value%10);
    }

    private void warehouse() {
        // Rotate one of several docks. The centre column forces a detour between pushes.
        String[] pattern=switch(rng.nextInt(3)) {
            case 0 -> new String[]{".......",".g...g.","...#...",".b...b.","...#...","...@...","......."};
            case 1 -> new String[]{"...#...",".g.#.g.","...#...", "..b.b..","...#...","...@...","......."};
            default -> new String[]{".......","..g.g..","...#...",".b...b.",".#...#.","...@...","......."};
        };
        int turns=rng.nextInt(4);
        for(int z=-3;z<=3;z++) for(int x=-3;x<=3;x++) {
            int u=x,v=z;
            for(int t=0;t<turns;t++) { int tmp=u; u=-v; v=tmp; }
            int id=switch(pattern[z+3].charAt(x+3)) {
                case '#' -> WALL; case 'b' -> BOX; case 'g' -> GOAL; case '@' -> BOT; default -> EMPTY;
            };
            set(u,v,id);
            goals[at(u,v)]=id==GOAL;
        }
    }

    private void glacier() {
        // Choose a reachable stop at least six slides away, not merely a square the skid crosses.
        for(int attempt=0;;attempt++) {
            square(3,EMPTY);
            for(int i=0;i<10;i++) set(rng.nextInt(7)-3,rng.nextInt(7)-3,WALL);
            set(0,0,EMPTY);
            int[] distance=new int[121];
            Arrays.fill(distance,-1);
            distance[60]=0;
            var queue=new ArrayDeque<Integer>(); queue.add(60);
            int last=60;
            while(!queue.isEmpty()) {
                last=queue.remove();
                for(int d:STEP) {
                    int to=last;
                    while(free(to+d)) to+=d;
                    if(distance[to]<0) { distance[to]=distance[last]+1; queue.add(to); }
                }
            }
            if(distance[last]>=6 || attempt>30 && distance[last]>=3) {
                goals[last]=true; tiles[last]=GOAL; tiles[60]=BOT;
                return;
            }
        }
    }

    private void optics() {
        square(3,EMPTY);
        set(-4,-2,LASER_IN); set(4,2,TARGET);
        int a=-3+rng.nextInt(2), b=rng.nextInt(2), c=2+rng.nextInt(2);
        int down=1+rng.nextInt(3), up=rng.nextInt(2)-1;
        set(a,-2,BACK); set(a,down,BACK); set(b,down,SLASH); set(b,up,SLASH);
        set(c,up,BACK); set(c,2,BACK);
        trace();
        for(int i=0;i<tiles.length;i++) if(tiles[i]==EMPTY && !ray.contains(i) && rng.nextInt(4)==0)
            tiles[i]=rng.nextBoolean() ? BACK : SLASH;
        for(int i=0;i<tiles.length;i++) if((tiles[i]==BACK || tiles[i]==SLASH) && rng.nextBoolean())
            tiles[i]=tiles[i]==BACK ? SLASH : BACK;
        set(a,-2,SLASH);
        trace();
    }

    boolean trace() {
        ray.clear();
        int p=at(-4,-2), dir=1;
        for(int step=0;step<200;step++) {
            ray.add(p);
            p+=STEP[dir];
            if(tiles[p]<0) return false;
            if(tiles[p]==TARGET) return true;
            if(tiles[p]==SLASH) dir^=1;
            else if(tiles[p]==BACK) dir^=3;
        }
        return false;
    }

    boolean playing() { return type==ECHO && get(0,2)>=59; }
    void pulse(int tick) {
        for(int i=0;i<5;i++) set(i-2,0,i+RED);
        if(tick>=code.length*2) { set(0,2,PLAY); return; }
        set(0,2,59+tick);
        if(tick%2==0) {
            note=code[tick/2];
            set(note-2,0,ON);
        }
    }

    private int[] runs(int line,boolean column,boolean original) {
        int[] counts=new int[3];
        int n=0,length=0;
        for(int i=0;i<=5;i++) {
            int x=column ? line : i, z=column ? i : line;
            if(i<5 && (original ? (picture[z] & (1<<x))!=0 : get(x-2,z-2)==ON)) length++;
            else if(length!=0) { counts[n++]=length; length=0; }
        }
        return Arrays.copyOf(counts,Math.max(1,n));
    }

    private void tower(int col) {
        int source=9;
        for(int c=-3;c<=3;c+=3) if(get(c,-3)==SELECT) source=c;
        int top=-2;
        while(top<=1 && get(col,top)==EMPTY) top++;
        if(source==9) {
            if(top<=1) set(col,-3,SELECT);
            return;
        }
        set(source,-3,OFF);
        if(source==col || top==-2) return;
        int from=-2;
        while(get(source,from)==EMPTY) from++;
        if(top<=1 && get(source,from)>get(col,top)) { message="size"; return; }
        set(col,top-1,get(source,from)); set(source,from,EMPTY);
        won=get(col,2)==GOAL && top==-1;
    }

    private boolean ordered() {
        for(int i=0;i<8;i++) if(get(i%3-1,i/3-1)!=i+1) return false;
        return true;
    }

    private void reveal(int p) {
        if(tiles[p]!=OFF || mines[p]) return;
        int n=0;
        for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++) if(mines[p+i+j*11]) n++;
        tiles[p]=n;
        if(n==0) for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++) reveal(p+i+j*11);
    }

    static int rotate(int tile) {
        int bits=tile-PIPE;
        return PIPE+(((bits<<1)&15)|(bits>>3));
    }

    private void circuit() {
        // A spanning tree supplies a known solution without any disconnected islands.
        square(2,PIPE);
        var visited=new ArrayList<Integer>();
        visited.add(60);
        while(visited.size()<25) {
            int cell=visited.get(rng.nextInt(visited.size())), dir=rng.nextInt(4);
            int next=cell+STEP[dir];
            if(tiles[next]!=PIPE || next==60) continue;
            visited.add(next);
            tiles[cell]|=1<<dir;
            tiles[next]|=1<<(dir^2);
        }
        for(int p:visited) for(int i=rng.nextInt(4);i>0;i--) tiles[p]=rotate(tiles[p]);
        if(connected()) tiles[visited.getLast()]=rotate(tiles[visited.getLast()]);
    }

    boolean connected() {
        var seen=new HashSet<Integer>();
        var queue=new ArrayDeque<Integer>();
        queue.add(60);
        while(!queue.isEmpty()) {
            int p=queue.remove();
            if(!seen.add(p)) continue;
            for(int i=0;i<4;i++) if((tiles[p]&1<<i)!=0) {
                int next=p+STEP[i];
                if(tiles[next]<PIPE || (tiles[next]&1<<(i^2))==0) return false;
                queue.add(next);
            }
        }
        return seen.size()==25;
    }

    private void bridge() {
        // Start with a long simple walk and keep only its footprint as a one-use bridge.
        while(true) {
            square(3,WALL);
            int p=at(rng.nextInt(7)-3,3);
            tiles[p]=START;
            int length=1;
            while(true) {
                var moves=new ArrayList<Integer>();
                for(int d:STEP) if(tiles[p+d]==WALL) moves.add(p+d);
                if(moves.isEmpty() || length>=29) break;
                p=moves.get(rng.nextInt(moves.size()));
                tiles[p]=EMPTY; length++;
            }
            if(length>=18) { tiles[p]=FINISH; return; }
        }
    }
}
