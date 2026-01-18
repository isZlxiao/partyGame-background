package top.iszlxiao.partygame.controller;


import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import top.iszlxiao.partygame.model.vo.Result;

@RestController
public class UserController {


    @PostMapping("/login")
    public Result login(@RequestParam String username, HttpSession session) {
        //TODO 校验密码
        //将用户名写入session
        session.setAttribute("user", username);

        Result result = new Result();
        result.setFlag(true);
        result.setMessage("登录成功");
        return result;
    }

}
