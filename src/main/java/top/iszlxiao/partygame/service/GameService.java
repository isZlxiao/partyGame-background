package top.iszlxiao.partygame.service;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import top.iszlxiao.partygame.mapper.WordPairMapper;
import top.iszlxiao.partygame.model.entity.WordPair;
import top.iszlxiao.partygame.model.vo.Room;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class GameService {

    // Store state in instance variables (Singleton)
    public final Map<String, Room> roomMap = new ConcurrentHashMap<>();
    public final Map<String, String> playerRoomMap = new ConcurrentHashMap<>();

    @Autowired
    private WordPairMapper wordPairMapper;

    // 移除硬编码的 initWords，完全依赖数据库数据

    /**
     * 加入或创建房间
     */
    public Room joinOrCreateRoom(String roomId, String user) {
        Room room = roomMap.get(roomId);
        if (room == null) {
            // 创建新房间
            room = new Room(roomId, user);
            roomMap.put(roomId, room);
        } else {
            // 加入现有房间
            // 允许重连：只要房间存在，就允许加入。
            // 如果已经在房间里，addPlayer 内部会自动去重，不会重复添加。
            // 关键是：如果是新连接/刷新页面，需要把人重新“认领”回房间。
            
            // 只有当房间状态是 WAITING 时才允许纯路人加入；
            // 如果是 PLAYING，只有已经在列表里的人（重连）才能加入。
            boolean isReconnecting = room.getPlayers().contains(user);
            if ("WAITING".equals(room.getStatus()) || isReconnecting) {
                room.addPlayer(user);
                // 重连时，如果玩家状态丢失（比如服务器重启了但房间对象还在内存残留? 不太可能，除非是部分逻辑丢失），这里可以兜底
                // 但目前 Room 对象在内存，只要 Room 没丢，playerAlive 就在。
            } else {
                // 游戏已开始且不是重连，拒绝加入 (或者可以作为观察者加入? 暂时返回null表示拒绝)
                return null; 
            }
        }
        // 更新玩家位置记录
        playerRoomMap.put(user, roomId);
        return room;
    }

    /**
     * 玩家离开逻辑
     */
    public void playerLeave(String player) {
        String roomId = playerRoomMap.get(player);
        if (roomId != null) {
            Room room = roomMap.get(roomId);
            if (room != null) {
                // 如果是 WAITING 状态，直接移除玩家
                if ("WAITING".equals(room.getStatus())) {
                    room.removePlayer(player);
                    // 如果房间空了，销毁房间
                    if (room.getPlayers().isEmpty()) {
                        roomMap.remove(roomId);
                    } else if (player.equals(room.getOwner())) {
                        // 如果房主走了，移交房主给第二个人
                        room.setOwner(room.getPlayers().get(0));
                    }
                } else {
                    // 如果是 PLAYING 状态，不移除玩家，仅标记(或保持在列表)以便重连
                    // 这里可以什么都不做，或者后续扩展一个 online status
                    // 只要不在 removePlayer 调用中，Room.players 里就还有他
                }
            }
            // 注意：playerRoomMap 可以移除，因为重连时 handleJoinRoom 会重新 put
            // 但如果移除，getRoomByPlayer 就会返回 null，导致心跳或其他逻辑找不到房间
            // 所以建议：如果是 PLAYING，也不要移除 playerRoomMap
            if (room != null && "WAITING".equals(room.getStatus())) {
                playerRoomMap.remove(player);
            }
        }
    }

    /**
     * 获取玩家当前房间
     */
    public Room getRoomByPlayer(String player) {
        String roomId = playerRoomMap.get(player);
        if (roomId == null) return null;
        return roomMap.get(roomId);
    }

    /**
     * 开始游戏核心逻辑: 洗牌、发牌
     */
    public void startGame(String roomId) {
        Room room = roomMap.get(roomId);
        if (room == null) return;

        // 1. 更改状态
        room.setStatus("PLAYING");
        
        // 2. 重置游戏数据 (复活所有玩家，清空投票)
        room.clearVotes();
        room.getPlayerAlive().clear();
        for (String player : room.getPlayers()) {
            room.getPlayerAlive().put(player, true);
        }
        room.getPlayerWords().clear();
        room.getPlayerIdentities().clear();

        // 3. 从数据库随机选词
        Long count = wordPairMapper.selectCount(null);
        if (count > 0) {
            int index = new Random().nextInt(count.intValue());
            // MyBatis-Plus pagination requires config, here we use simple limit offset
            // Assuming IDs are contiguous is risky, so using limit offset is safer
            // SELECT * FROM word_pair LIMIT index, 1
            // However MP selectPage is better but requires interceptor config.
            // Let's use a simple wrapper with last() for LIMIT
            com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<WordPair> queryWrapper = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
            queryWrapper.last("LIMIT 1 OFFSET " + index);
            WordPair wordPair = wordPairMapper.selectOne(queryWrapper);
            
            if (wordPair != null) {
                room.setCurrentWordPair(new String[]{wordPair.getCivilianWord(), wordPair.getSpyWord()});
            }
        } else {
             // 数据库为空时的兜底提示
             room.setCurrentWordPair(new String[]{"(无词库)", "(请导入数据库)"});
        }
        
        String[] words = room.getCurrentWordPair();
        String civilianWord = words[0]; 
        String spyWord = words[1];     

        // 3. 准备玩家列表并打乱顺序 (Shuffle)
        List<String> players = new ArrayList<>(room.getPlayers());
        Collections.shuffle(players);

        // 4. 分配身份
        // 确保卧底人数不超过玩家总数的一半 (至少1个)
        int validSpyCount = Math.min(room.getSpyCount(), (players.size() - 1) / 2);
        if (validSpyCount < 1) validSpyCount = 1; 

        for (int i = 0; i < players.size(); i++) {
            String player = players.get(i);
            if (i < validSpyCount) {
                room.getPlayerIdentities().put(player, "SPY");
                room.getPlayerWords().put(player, spyWord);
            } else {
                room.getPlayerIdentities().put(player, "CIVILIAN");
                room.getPlayerWords().put(player, civilianWord);
            }
        }
    }

    /**
     * 玩家投票
     *
     * @param roomId 房间号
     * @param voter  投票者
     * @param target 被投者
     * @return 0=继续, 1=本轮结束
     */
    public int vote(String roomId, String voter, String target) {
        Room room = roomMap.get(roomId);
        if (room == null || !"PLAYING".equals(room.getStatus())) return 0;

        // 只有存活的玩家才能投票
        if (Boolean.TRUE.equals(room.getPlayerAlive().get(voter))) {
            room.getCurrentVotes().put(voter, target);
        }

        // 检查是否所有存活玩家都投了票
        long aliveCount = room.getPlayerAlive().values().stream().filter(Boolean::booleanValue).count();
        if (room.getCurrentVotes().size() >= aliveCount) {
            return 1; // 所有人都投完了
        }
        return 0; // 继续等待
    }

    /**
     * 结算投票结果
     */
    public Map<String, Object> settleVote(String roomId) {
        Room room = roomMap.get(roomId);
        Map<String, Object> result = new HashMap<>();
        if (room == null) return result;

        // 1. 计票
        Map<String, Integer> voteCounts = new HashMap<>();
        for (String target : room.getCurrentVotes().values()) {
            voteCounts.put(target, voteCounts.getOrDefault(target, 0) + 1);
        }

        // 2. 找出票数最高者
        int maxVotes = 0;
        List<String> eliminatedCandidates = new ArrayList<>();

        for (Map.Entry<String, Integer> entry : voteCounts.entrySet()) {
            if ("ABSTAIN".equals(entry.getKey())) continue; // 跳过弃票选项

            if (entry.getValue() > maxVotes) {
                maxVotes = entry.getValue();
                eliminatedCandidates.clear();
                eliminatedCandidates.add(entry.getKey());
            } else if (entry.getValue() == maxVotes) {
                eliminatedCandidates.add(entry.getKey());
            }
        }

        // 3. 处理淘汰 (如果有平票，本轮没人淘汰 - 简化规则)
        String eliminatedPlayer = null;
        if (eliminatedCandidates.size() == 1) {
            eliminatedPlayer = eliminatedCandidates.get(0);
            room.getPlayerAlive().put(eliminatedPlayer, false);
            result.put("eliminated", eliminatedPlayer);
        } else {
            result.put("eliminated", null); // 平票
        }

        // 4. 清除本轮投票
        room.clearVotes();

        // 5. 胜负判定
        // 统计存活的平民和卧底人数
        int aliveSpies = 0;
        int aliveCivilians = 0;
        for (Map.Entry<String, Boolean> entry : room.getPlayerAlive().entrySet()) {
            if (entry.getValue()) { // 如果存活
                String role = room.getPlayerIdentities().get(entry.getKey());
                if ("SPY".equals(role)) {
                    aliveSpies++;
                } else {
                    aliveCivilians++;
                }
            }
        }

        if (aliveSpies == 0) {
            // 平民胜利
            room.setStatus("WAITING"); // 游戏结束，回到等待
            result.put("status", "GAME_OVER");
            result.put("winner", "CIVILIAN");
            result.put("identities", room.getPlayerIdentities()); // 公布身份
            // 公布词语
            String[] words = room.getCurrentWordPair();
            if (words != null && words.length >= 2) {
                result.put("civilianWord", words[0]);
                result.put("spyWord", words[1]);
            }
        } else if (aliveSpies >= aliveCivilians) {
            // 卧底胜利
            room.setStatus("WAITING");
            result.put("status", "GAME_OVER");
            result.put("winner", "SPY");
            result.put("identities", room.getPlayerIdentities());
            // 公布词语
            String[] words = room.getCurrentWordPair();
            if (words != null && words.length >= 2) {
                result.put("civilianWord", words[0]);
                result.put("spyWord", words[1]);
            }
        } else {
            // 游戏继续
            result.put("status", "CONTINUE");
        }

        return result;
    }
}
