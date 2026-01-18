package top.iszlxiao.partygame.service;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import top.iszlxiao.partygame.model.entity.WordPair;
import top.iszlxiao.partygame.model.vo.Room;
import top.iszlxiao.partygame.repository.WordPairRepository;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class GameService {

    // Store state in instance variables (Singleton)
    public final Map<String, Room> roomMap = new ConcurrentHashMap<>();
    public final Map<String, String> playerRoomMap = new ConcurrentHashMap<>();

    @Autowired
    private WordPairRepository wordPairRepository;

    @PostConstruct
    public void initWords() {
        if (wordPairRepository.count() == 0) {
            // Init with default words if DB is empty
            List<WordPair> defaults = Arrays.asList(
                    new WordPair("眼镜", "墨镜"),
                    new WordPair("牛奶", "豆浆"),
                    new WordPair("保安", "保镖"),
                    new WordPair("麦当劳", "肯德基"),
                    new WordPair("可口可乐", "百事可乐"),
                    new WordPair("包子", "饺子")
            );
            wordPairRepository.saveAll(defaults);
        }
    }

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
            // 1. 如果在等待中且不在房间内 -> 加入
            if ("WAITING".equals(room.getStatus()) && !room.getPlayers().contains(user)) {
                room.addPlayer(user);
            }
            // 2. TODO: 重连逻辑 (后续添加)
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
                room.removePlayer(player);
                // 如果房间空了，销毁房间
                if (room.getPlayers().isEmpty()) {
                    roomMap.remove(roomId);
                } else if (player.equals(room.getOwner())) {
                    // 如果房主走了，移交房主给第二个人
                    room.setOwner(room.getPlayers().get(0));
                }
            }
            playerRoomMap.remove(player);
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

        // 2. 从数据库随机选词
        long count = wordPairRepository.count();
        if (count > 0) {
            int index = new Random().nextInt((int) count);
            org.springframework.data.domain.Page<WordPair> page = wordPairRepository.findAll(org.springframework.data.domain.PageRequest.of(index, 1));
            if (page.hasContent()) {
                WordPair wordPair = page.getContent().get(0);
                room.setCurrentWordPair(new String[]{wordPair.getCivilianWord(), wordPair.getSpyWord()});
            }
        } else {
             // Fallback
             room.setCurrentWordPair(new String[]{"苹果", "梨"});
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
}
