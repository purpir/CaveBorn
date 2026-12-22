package ru.purpir.factory;

import java.util.*;

import static ru.purpir.factory.Board.*;

/** Standalone puzzle checks. The physical freight route is exercised by FactoryTest in a server world. */
public class BoardTest {
    private static void press(Board b,int p) { b.play(p,false,b.type==Trial.BRIDGE); }
    private static int find(Board b,int symbol) {
        for(int p=0;p<121;p++) if(b.tiles[p]==symbol) return p;
        throw new AssertionError("Missing "+symbol);
    }

    private static void hanoi(Board b,int n,int from,int to) {
        if(n==0) return;
        int other=-from-to;
        hanoi(b,n-1,from,other);
        press(b,at(from,0)); press(b,at(to,0));
        hanoi(b,n-1,other,to);
    }

    private static boolean pipe(int[] data,int index) {
        if(index==25) {
            var seen=new HashSet<Integer>();
            var cells=new ArrayDeque<Integer>();
            cells.add(60);
            while(!cells.isEmpty()) {
                int p=cells.remove();
                if(!seen.add(p)) continue;
                for(int d=0;d<4;d++) if((data[p]&1<<d)!=0) cells.add(p+STEP[d]);
            }
            return seen.size()==25;
        }
        int x=index%5-2,z=index/5-2,p=at(x,z);
        for(int i=0;i<4;i++) {
            int v=data[p]-PIPE;
            if (((v&1)!=0)==(z>-2 && (data[p-11]&4)!=0)
                && ((v&8)!=0)==(x>-2 && (data[p-1]&2)!=0)
                && (x!=2 || (v&2)==0) && (z!=2 || (v&4)==0) && pipe(data,index+1)) return true;
            data[p]=rotate(data[p]);
        }
        return false;
    }

    private static boolean beam(int[] tiles,int pos,int dir,Set<Integer> fixed) {
        int p=pos+STEP[dir];
        int v=tiles[p];
        if(v==TARGET) return true;
        if(v<0) return false;
        if(v==EMPTY) return beam(tiles,p,dir,fixed);
        if(!fixed.add(p)) return false;
        for(int mirror:new int[]{SLASH,BACK}) {
            tiles[p]=mirror;
            if(beam(tiles,p,dir^(mirror==SLASH ? 1 : 3),fixed)) return true;
        }
        fixed.remove(p);
        tiles[p]=v;
        return false;
    }

    private static boolean bridge(Board b,int p,int left,ArrayList<Integer> path) {
        if(b.tiles[p]==FINISH) {
            if(left!=0) return false;
            path.add(p);
            return true;
        }
        if(b.tiles[p]!=EMPTY && b.tiles[p]!=START || path.contains(p)) return false;
        path.add(p);
        for(int d:STEP) if(bridge(b,p+d,left-1,path)) return true;
        path.removeLast();
        return false;
    }

    private static void solve(Board b,int seed) {
        switch(b.type) {
            case SWITCHBOARD -> {
                for(int i=1;i<=511 && !b.won;i++) {
                    int bit=Integer.numberOfTrailingZeros(i);
                    press(b,at(bit%3-1,bit/3-1));
                }
            }
            case LASER -> {
                int[] goal=b.tiles.clone();
                if(!beam(goal,find(b,LASER_IN),1,new HashSet<>())) throw new AssertionError("beam");
                for(int i=0;i<121;i++) if(goal[i]!=b.tiles[i]) press(b,i);
                if(!b.won) press(b,find(b,LASER_IN));
            }
            case CIRCUIT -> {
                int[] goal=b.tiles.clone();
                if(!pipe(goal,0)) throw new AssertionError("pipe");
                for(int i=0;i<121;i++) for(int j=0;j<3 && goal[i]!=b.tiles[i];j++) press(b,i);
            }
            case ECHO -> {
                press(b,find(b,PLAY));
                var notes=new ArrayList<Integer>();
                for(int i=0;i<=14;i++) {
                    b.pulse(i);
                    if(i%2==0 && i<14) notes.add(find(b,ON));
                }
                for(int note:notes) press(b,note);
            }
            case ARCHIVE, SAFE -> {
                for(int i=0;i<4;i++) {
                    if(b.type==Trial.ARCHIVE) b.code[i]=(seed+i)%10;
                    for(int j=0;j<b.code[i];j++) press(b,at(2*i-3,0));
                }
                press(b,find(b,PLAY));
            }
            case TOWERS -> hanoi(b,4,x(find(b,DISC)),x(find(b,GOAL)));
            case LOOM -> {
                for(int i=0;i<25;i++) if((b.picture[i/5]&1<<i%5)!=0) press(b,at(i%5-2,i/5-2));
            }
            case MINES -> {
                for(int i=0;i<121;i++) if(!b.mines[i] && b.tiles[i]==OFF) press(b,i);
            }
            case BRIDGE -> {
                var moves=new ArrayList<Integer>();
                int count=(int)Arrays.stream(b.tiles).filter(v->v==EMPTY).count()+1;
                if(!bridge(b,find(b,START),count,moves)) throw new AssertionError("bridge");
                moves.forEach(p->press(b,p));
            }
            case SCALES -> {
                for(int assignment=1;assignment<19683;assignment++) {
                    int[] total=new int[3];
                    for(int j=1,n=assignment;j<=9;j++,n/=3) total[n%3]+=j;
                    if(total[0]!=b.tiles[at(-3,-2)]*10+b.tiles[at(-2,-2)] ||
                       total[1]!=b.tiles[at(0,-2)]*10+b.tiles[at(1,-2)]) continue;
                    for(int j=1,n=assignment;j<=9;j++,n/=3)
                        for(int k=0;k<n%3;k++) press(b,at(j-5,1));
                    break;
                }
            }
            case FORKLIFT, ICE -> {
                var queue=new ArrayDeque<int[]>();
                var seen=new HashSet<String>();
                int[] keys={find(b,NORTH),find(b,SOUTH),find(b,EAST),find(b,WEST)};
                queue.add(b.tiles.clone());
                while(!queue.isEmpty() && !b.won) {
                    var current=queue.remove();
                    for(int key:keys) {
                        System.arraycopy(current,0,b.tiles,0,121);
                        press(b,key);
                        if(b.won) break;
                        if(seen.add(Arrays.toString(b.tiles))) queue.add(b.tiles.clone());
                    }
                }
            }
            case SLIDER -> {
                // Invert the deterministic shuffle, including the guard against a solved initial board.
                int hole=at(1,1),prev=-1;
                var history=new ArrayList<Integer>();
                var random=new Random(seed);
                for(int n=0;n<100;n++) {
                    int to;
                    do to=hole+STEP[random.nextInt(4)]; while(b.tiles[to]<0 || to==prev);
                    history.add(hole); prev=hole; hole=to;
                }
                if(b.tiles[hole]!=EMPTY) press(b,hole);
                history.reversed().forEach(p->press(b,p));
            }
            default -> throw new AssertionError(b.type);
        }
        if(!b.won) throw new AssertionError(b.type+" seed="+seed);
    }

    public static void main(String[] args) {
        for(Trial type:Trial.values()) if(type!=Trial.FREIGHT) {
            int count=type==Trial.FORKLIFT ? 8 : 100;
            for(int i=0;i<count;i++) solve(new Board(type,i),i);
            System.out.println(type+" x "+count+" OK");
        }
    }
}
