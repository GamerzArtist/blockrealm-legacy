package com.voxelforge.game;
import java.util.HashMap;
import java.util.Map;
/** A finger owns its initial role until that finger is released. */
final class PocketInput {
    enum Role { MOVE, LOOK, JUMP, BUTTON }
    interface Sink { void movement(float x,float y); void look(float dx,float dy); void jump(boolean down); }
    private static final class Touch {
        final Role role; final float cx,cy,radius;
        float x,y;
        Touch(Role role,float x,float y,float cx,float cy,float radius){this.role=role;this.x=x;this.y=y;this.cx=cx;this.cy=cy;this.radius=radius;}
    }
    private final Map<Integer,Touch> owners=new HashMap<>();
    private final Sink sink;
    private float gain=.006f;
    private boolean inverted;
    PocketInput(Sink sink){this.sink=sink;}
    void configure(float gain,boolean inverted){if(Float.isFinite(gain)&&gain>0)this.gain=gain;this.inverted=inverted;}
    boolean begin(int id,Role role,float x,float y,float cx,float cy,float radius){
        if(id<0||role==null||owners.containsKey(id)||!Float.isFinite(x)||!Float.isFinite(y)||!Float.isFinite(cx)||!Float.isFinite(cy)||!Float.isFinite(radius)||radius<=0)return false;
        if(role!=Role.BUTTON)for(Touch t:owners.values())if(t.role==role)return false;
        Touch t=new Touch(role,x,y,cx,cy,radius);owners.put(id,t);
        if(role==Role.MOVE)movement(t,x,y);
        if(role==Role.JUMP)sink.jump(true);
        return true;
    }
    void move(int id,float x,float y){
        Touch t=owners.get(id);if(t==null||!Float.isFinite(x)||!Float.isFinite(y))return;
        if(t.role==Role.MOVE)movement(t,x,y);
        else if(t.role==Role.LOOK)sink.look((x-t.x)*gain,(y-t.y)*gain*(inverted?-1:1));
        t.x=x;t.y=y;
    }
    private void movement(Touch t,float x,float y){
        float a=(x-t.cx)/t.radius,b=(y-t.cy)/t.radius,len=(float)Math.hypot(a,b);
        float amount=len<.12f?0:Math.min(1f,(len-.12f)/.88f);
        sink.movement(len>0?a/len*amount:0,len>0?b/len*amount:0);
    }
    void end(int id){Touch t=owners.remove(id);if(t==null)return;if(t.role==Role.MOVE)sink.movement(0,0);if(t.role==Role.JUMP)sink.jump(false);}
    void cancel(){owners.clear();sink.movement(0,0);sink.jump(false);}
    boolean owns(int id,Role role){Touch t=owners.get(id);return t!=null&&t.role==role;}
}
