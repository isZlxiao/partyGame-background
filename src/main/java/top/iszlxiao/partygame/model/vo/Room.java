package top.iszlxiao.partygame.model.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Data
public class Room {
    private String roomId;
    private String owner;           // 房主
    private List<String> players;   // 玩家列表
    private String status;          // 状态：WAITING, PLAYING

    // --- 谁是卧底 游戏专属数据 ---

    // 卧底人数配置 (默认1人)
    private int spyCount = 1;

    // 玩家拿到的词语 (Key: 用户名, Value: 词语)
    private Map<String, String> playerWords = new ConcurrentHashMap<>();

    // 玩家身份 (Key: 用户名, Value: "SPY"卧底 / "CIVILIAN"平民)
    private Map<String, String> playerIdentities = new ConcurrentHashMap<>();

    // 本局的词语对 [平民词, 卧底词]
    private String[] currentWordPair;

    // 玩家存活状态 (Key: 用户名, Value: true活着 / false出局)
    private Map<String, Boolean> playerAlive = new ConcurrentHashMap<>();

    // 玩家当前投票 (Key: 投票者, Value: 被投者)
    private Map<String, String> currentVotes = new ConcurrentHashMap<>();

    public Room(String roomId, String owner) {
        this.roomId = roomId;
        this.owner = owner;
        this.players = new ArrayList<>();
        this.players.add(owner);
        this.status = "WAITING";
    }

    public void addPlayer(String player) {
        if (!players.contains(player)) {
            players.add(player);
            // 默认存活
            playerAlive.put(player, true);
        }
    }

    public void removePlayer(String player) {
        players.remove(player);
        // 清理该玩家的游戏数据
        playerWords.remove(player);
        playerIdentities.remove(player);
        playerAlive.remove(player);
        currentVotes.remove(player);
    }
    
    // 清除上一轮投票
    public void clearVotes() {
        currentVotes.clear();
    }
}