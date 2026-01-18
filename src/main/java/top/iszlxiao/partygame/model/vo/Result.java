package top.iszlxiao.partygame.model.vo;

import lombok.Data;

@Data
public class Result<T> {
    private Boolean flag;
    private String message;
    private T data; // 新增 data 字段存放返回数据

    public static <T> Result<T> success(T data) {
        Result<T> r = new Result<>();
        r.setFlag(true);
        r.setData(data);
        return r;
    }
    // ... fail 方法
}