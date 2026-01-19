package top.iszlxiao.partygame.ws;

import com.alibaba.fastjson.JSONObject;
import jakarta.servlet.http.HttpSession;
import jakarta.websocket.*;
import jakarta.websocket.server.ServerEndpoint;
import org.springframework.stereotype.Component;
import top.iszlxiao.partygame.model.vo.Message;
import top.iszlxiao.partygame.model.vo.Room;
import top.iszlxiao.partygame.service.GameService;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@ServerEndpoint(value = "/party", configurator = interceptor.class)
@Component
public class PartyEndPoint {

    private static GameService gameService;

    @org.springframework.beans.factory.annotation.Autowired
    public void setGameService(GameService gameService) {
        PartyEndPoint.gameService = gameService;
    }

    // 静态变量：存储所有在线 WebSocket 连接
    private static final Map<String, Session> onlineUsersSession = new ConcurrentHashMap<>();

    @OnOpen
    public void onOpen(Session session, EndpointConfig config) {
        HttpSession httpSession = (HttpSession) config.getUserProperties().get(HttpSession.class.getName());
        if (httpSession == null || httpSession.getAttribute("user") == null) {
            try { session.close(); } catch (IOException e) {}
            return;
        }
        String user = (String) httpSession.getAttribute("user");
        session.getUserProperties().put("currentUser", user);
        onlineUsersSession.put(user, session);
        System.out.println("用户上线: " + user);
    }

    @OnMessage
    public void onMessage(String message, Session session) {
        try {
            String currentUser = (String) session.getUserProperties().get("currentUser");
            if (currentUser == null) return;

            Message msg = JSONObject.parseObject(message, Message.class);

            switch (msg.getType()) {
                case CHAT:
                    handleChat(currentUser, msg);
                    break;
                case JOIN_ROOM:
                    handleJoinRoom(currentUser, msg.getMessage(), session);
                    break;
                case START_GAME:
                    handleStartGame(currentUser);
                    break;
                case GAME_ACTION:
                    // 处理投票指令 (GAME_ACTION 消息格式: "VOTE:targetUser")
                    if (msg.getMessage().startsWith("VOTE:")) {
                        String target = msg.getMessage().substring(5);
                        handleVote(currentUser, target);
                    }
                    break;
                default:
                    break;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @OnClose
    public void onClose(Session session) {
        String user = (String) session.getUserProperties().get("currentUser");
        if (user != null) {
            onlineUsersSession.remove(user);
            gameService.playerLeave(user);
        }
    }

    // ----------------- 业务逻辑处理 -----------------

    /**
     * 处理加入/创建房间
     */
    private void handleJoinRoom(String user, String roomId, Session session) throws IOException {
        if (roomId == null || roomId.trim().isEmpty()) return;

        // 1. 调用 Service
        Room room = gameService.joinOrCreateRoom(roomId, user);

        // 2. 通知自己：JOIN_SUCCESS
        JSONObject resp = new JSONObject();
        resp.put("type", "JOIN_SUCCESS");
        resp.put("roomInfo", room);
        session.getBasicRemote().sendText(resp.toJSONString());

        // 3. 广播给房间其他人：PLAYER_JOINED
        JSONObject broadcastMsg = new JSONObject();
        broadcastMsg.put("type", "PLAYER_JOINED");
        broadcastMsg.put("user", user);
        broadcastMsg.put("roomInfo", room); // 发送最新的房间状态以便他人更新列表
        broadcastToRoom(room, broadcastMsg.toJSONString());
    }

    /**
     * 处理开始游戏 (分发词语)
     */
    private void handleStartGame(String user) throws IOException {
        Room room = gameService.getRoomByPlayer(user);
        if (room != null && user.equals(room.getOwner())) {
            // 1. Service 发牌
            gameService.startGame(room.getRoomId());

            // 2. 私密发送给每个人
            for (String player : room.getPlayers()) {
                String word = room.getPlayerWords().get(player);
                String identity = room.getPlayerIdentities().get(player);

                JSONObject gameStartMsg = new JSONObject();
                gameStartMsg.put("type", "GAME_STARTED");
                gameStartMsg.put("word", word);
                gameStartMsg.put("identity", identity);
                gameStartMsg.put("roomInfo", room); // 新增：携带最新房间状态(包含复活后的 playerAlive)

                sendToUser(player, gameStartMsg.toJSONString());
            }
        }
    }

    /**
     * 处理投票逻辑
     */
    private void handleVote(String voter, String target) throws IOException {
        Room room = gameService.getRoomByPlayer(voter);
        if (room == null) return;

        // 1. 调用 Service 投票
        int result = gameService.vote(room.getRoomId(), voter, target);

        // 2. 广播 "投票进度更新" (不广播谁投了谁，只广播进度)
        JSONObject updateMsg = new JSONObject();
        updateMsg.put("type", "VOTE_UPDATE");
        updateMsg.put("voteCount", room.getCurrentVotes().size());
        updateMsg.put("aliveCount", room.getPlayerAlive().values().stream().filter(Boolean::booleanValue).count());
        broadcastToRoom(room, updateMsg.toJSONString());

        // 3. 如果所有人投完 (result == 1)，进行结算
        if (result == 1) {
            Map<String, Object> settlement = gameService.settleVote(room.getRoomId());
            
            // 广播结算结果
            JSONObject roundMsg = new JSONObject();
            roundMsg.put("type", "ROUND_REPORT");
            roundMsg.put("eliminated", settlement.get("eliminated")); // 被淘汰者 (可能为null)
            
            String status = (String) settlement.get("status");
            if ("GAME_OVER".equals(status)) {
                roundMsg.put("type", "GAME_OVER");
                roundMsg.put("winner", settlement.get("winner"));
                roundMsg.put("identities", settlement.get("identities"));
                // 携带词语信息
                roundMsg.put("civilianWord", settlement.get("civilianWord"));
                roundMsg.put("spyWord", settlement.get("spyWord"));
            }
            
            broadcastToRoom(room, roundMsg.toJSONString());
        }
    }

    /**
     * 处理普通聊天
     */
    private void handleChat(String user, Message msg) throws IOException {
        Room room = gameService.getRoomByPlayer(user);
        JSONObject chatMsg = new JSONObject();
        chatMsg.put("type", "CHAT");
        chatMsg.put("fromUser", user);
        chatMsg.put("content", msg.getMessage()); // 前端 store 接收的是 content

        if (room != null) {
            broadcastToRoom(room, chatMsg.toJSONString());
        } else {
            // 回显给自己
            sendToUser(user, chatMsg.toJSONString());
        }
    }

    // ----------------- 工具方法 -----------------
    private void sendToUser(String user, String msg) throws IOException {
        Session s = onlineUsersSession.get(user);
        if (s != null && s.isOpen()) {
            s.getBasicRemote().sendText(msg);
        }
    }

    private void broadcastToRoom(Room room, String msg) {
        if(room == null || room.getPlayers() == null) return;
        for (String player : room.getPlayers()) {
            try {
                sendToUser(player, msg);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }
}