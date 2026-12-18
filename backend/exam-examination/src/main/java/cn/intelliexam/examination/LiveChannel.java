package cn.intelliexam.examination;

import cn.intelliexam.common.*;
import cn.intelliexam.security.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.*;
import org.springframework.http.server.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.*;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.io.IOException;

/** 每个实例独立按场次跟随数据库公告序号。仅推送变更通知，正文由经过鉴权的快照提供。 */
@Configuration
@EnableWebSocket
public class LiveChannel extends TextWebSocketHandler implements WebSocketConfigurer,HandshakeInterceptor {
    private final StringRedisTemplate redis;
    private final Db db;
    private final Json json;
    private final Sessions sessions;
    private final Proctor proctor;
    private final String[] origins;
    private static final class Peer {
        final WebSocketSession socket;
        final String sid;
        final long user,exam;
        volatile long sequence=-1;
        volatile long lastSeen=System.nanoTime();
        volatile boolean subscribed;
        Peer(WebSocketSession session,String[] keys){
            socket=new ConcurrentWebSocketSessionDecorator(session,2500,32768);
            user=Long.parseLong(keys[0]);sid=keys[1];exam=Long.parseLong(keys[2]);
        }
    }
    private final Map<String,Peer> clients=new ConcurrentHashMap<>();
    public LiveChannel(StringRedisTemplate redis,Db db,Json json,Sessions sessions,Proctor proctor,
                       @Value("${ie.allowed-origins}") String[] origins){
        this.redis=redis;this.db=db;this.json=json;this.sessions=sessions;this.proctor=proctor;this.origins=origins;
    }
    @Override public void registerWebSocketHandlers(WebSocketHandlerRegistry registry){
        registry.addHandler(this,"/api/v1/live").addInterceptors(this).setAllowedOrigins(origins);
    }
    @Override public boolean beforeHandshake(ServerHttpRequest request,ServerHttpResponse response,WebSocketHandler ws,Map<String,Object> attrs){
        try{
            String ticket=UriComponentsBuilder.fromUri(request.getURI()).build().getQueryParams().getFirst("ticket");
            if(ticket==null||ticket.length()>100)throw Problem.unauthenticated();
            String value=redis.opsForValue().getAndDelete("ie:v2:live:"+Crypto.digest(ticket));
            if(value==null)throw Problem.unauthenticated();
            String[] keys=value.split(":");
            var actor=sessions.verify(keys[1],Long.parseLong(keys[0]));
            proctor.authorize(actor,Long.parseLong(keys[2]));
            attrs.put("keys",keys);return true;
        }catch(RuntimeException denied){response.setStatusCode(HttpStatus.FORBIDDEN);return false;}
    }
    @Override public void afterHandshake(ServerHttpRequest r,ServerHttpResponse response,WebSocketHandler ws,Exception e){}
    @Override public void afterConnectionEstablished(WebSocketSession session){
        session.setTextMessageSizeLimit(1024);
        clients.put(session.getId(),new Peer(session,(String[])session.getAttributes().get("keys")));
    }
    @Override protected void handleTextMessage(WebSocketSession session,TextMessage message)throws Exception{
        var peer=clients.get(session.getId());
        if(peer==null)return;
        try{
            boolean ping="ping".equals(message.getPayload());
            if(ping&&!peer.subscribed||!ping&&!String.valueOf(peer.exam).equals(json.object(message.getPayload()).get("examId")))
                throw Problem.denied();
            proctor.authorize(sessions.verify(peer.sid,peer.user),peer.exam);
            peer.lastSeen=System.nanoTime();
            push(peer,latest(peer.exam),ping?"PONG":"SUBSCRIBED");
            peer.subscribed=true;
        }catch(RuntimeException ex){drop(peer);}
    }
    private Row latest(long id){
        return db.one("select notice_sequence,policy_version,utc_timestamp(3) as server_time from exam where id=?",id);
    }
    private void push(Peer peer,Row row,String type)throws IOException{
        long seq=row.id("noticeSequence");
        if(type.equals("UPDATED")&&seq<=peer.sequence)return;
        peer.socket.sendMessage(new TextMessage(json.write(Map.of("examId",String.valueOf(peer.exam),"sequence",seq,
            "eventType",type,"serverTime",row.time("serverTime"),"policyVersion",row.num("policyVersion")))));
        peer.sequence=seq;
    }
    @Scheduled(fixedDelay=900)
    public void broadcast(){
        Map<Long,Row> newest=new HashMap<>();
        for(var peer:clients.values()){
            if(System.nanoTime()-peer.lastSeen>(peer.subscribed?45L:10L)*1_000_000_000L){drop(peer);continue;}
            if(!peer.subscribed)continue;
            try{
                var row=newest.computeIfAbsent(peer.exam,this::latest);
                if(row.id("noticeSequence")>peer.sequence){
                    proctor.authorize(sessions.verify(peer.sid,peer.user),peer.exam);
                    push(peer,row,"UPDATED");
                }
            }catch(Exception ex){drop(peer);}
        }
    }
    private void drop(Peer peer){
        clients.remove(peer.socket.getId());
        try{peer.socket.close(CloseStatus.POLICY_VIOLATION);}catch(IOException ignored){/* 对端已断线 */}
    }
    @Override public void afterConnectionClosed(WebSocketSession session,CloseStatus status){clients.remove(session.getId());}
}
