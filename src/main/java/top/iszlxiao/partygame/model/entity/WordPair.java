package top.iszlxiao.partygame.model.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Entity
@NoArgsConstructor
public class WordPair {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String civilianWord; // 平民词
    private String spyWord;      // 卧底词

    public WordPair(String civilianWord, String spyWord) {
        this.civilianWord = civilianWord;
        this.spyWord = spyWord;
    }
}
