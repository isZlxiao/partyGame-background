package top.iszlxiao.partygame.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import top.iszlxiao.partygame.model.entity.WordPair;

@Repository
public interface WordPairRepository extends JpaRepository<WordPair, Long> {
}
