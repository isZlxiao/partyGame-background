package top.iszlxiao.partygame.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@TableName("word_pair")
@NoArgsConstructor
public class WordPair {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String civilianWord; // 平民词
    private String spyWord;      // 卧底词

    public WordPair(String civilianWord, String spyWord) {
        this.civilianWord = civilianWord;
        this.spyWord = spyWord;
    }
}
