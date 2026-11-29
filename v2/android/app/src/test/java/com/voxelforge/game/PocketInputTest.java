package com.voxelforge.game;
import org.junit.Test;
import static org.junit.Assert.*;
public class PocketInputTest {
    static final class State implements PocketInput.Sink{
        float x,y,dx,dy;boolean jump;
        public void movement(float x,float y){this.x=x;this.y=y;}
        public void look(float x,float y){dx+=x;dy+=y;}
        public void jump(boolean v){jump=v;}
    }
    @Test public void independentFingerOwnership(){
        State s=new State();PocketInput p=new PocketInput(s);
        assertTrue(p.begin(4,PocketInput.Role.MOVE,50,50,50,50,40));
        p.move(4,50,20);assertTrue(s.y<-.5f);
        assertTrue(p.begin(7,PocketInput.Role.LOOK,200,200,0,0,1));
        p.move(7,240,180);assertTrue(s.dx>0);assertTrue(s.dy<0);
        assertTrue(s.y<-.5f);assertFalse(p.begin(8,PocketInput.Role.LOOK,300,300,0,0,1));
        p.end(7);assertTrue(p.owns(4,PocketInput.Role.MOVE));assertTrue(s.y<-.5f);
        p.end(4);assertEquals(0,s.y,0f);
    }
    @Test public void releasingMovementDoesNotStopCamera(){
        State s=new State();PocketInput p=new PocketInput(s);
        p.begin(1,PocketInput.Role.MOVE,10,10,10,10,40);p.begin(2,PocketInput.Role.LOOK,40,40,0,0,1);
        p.end(1);p.move(2,60,50);assertTrue(s.dx>0&&s.dy>0);assertEquals(0,s.y,0f);
    }
    @Test public void jumpAndCancellation(){
        State s=new State();PocketInput p=new PocketInput(s);
        p.begin(1,PocketInput.Role.MOVE,0,0,0,0,20);p.move(1,0,-20);
        p.begin(2,PocketInput.Role.JUMP,0,0,0,0,1);assertTrue(s.jump);
        p.end(99);assertTrue(s.jump);p.cancel();assertFalse(s.jump);assertEquals(0,s.y,0f);assertFalse(p.owns(1,PocketInput.Role.MOVE));
    }
    @Test public void deadzoneAndInvertAreExplicit(){
        State s=new State();PocketInput p=new PocketInput(s);
        p.begin(1,PocketInput.Role.MOVE,1,1,0,0,40);assertEquals(0,s.x,0f);
        p.configure(.01f,true);p.begin(2,PocketInput.Role.LOOK,0,0,0,0,1);p.move(2,10,10);assertEquals(.1f,s.dx,.0001f);assertEquals(-.1f,s.dy,.0001f);
    }
}
