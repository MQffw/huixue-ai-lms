package com.huixuetong.controller;

import com.huixuetong.mapper.MessageMapper;
import com.huixuetong.pojo.HxtMessage;
import com.huixuetong.pojo.Result;
import com.huixuetong.utils.CurrentHolder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 站内信：登录用户（教师/学生）均可访问，只看自己收到的消息。
 */
@Tag(name = "站内信", description = "本人消息的查看与已读")
@RestController
@RequestMapping("/messages")
@RequiredArgsConstructor
public class MessageController {

    private final MessageMapper messageMapper;

    private int receiverType() {
        return "student".equalsIgnoreCase(CurrentHolder.getUserType()) ? 2 : 1;
    }

    @Operation(summary = "我的消息列表")
    @GetMapping
    public Result list() {
        return Result.success(messageMapper.findByReceiver(CurrentHolder.getId(), receiverType()));
    }

    @Operation(summary = "未读数")
    @GetMapping("/unread-count")
    public Result unreadCount() {
        return Result.success(messageMapper.countUnread(CurrentHolder.getId(), receiverType()));
    }

    @Operation(summary = "标记已读")
    @PostMapping("/{id}/read")
    public Result markRead(@PathVariable Integer id) {
        messageMapper.markRead(id);
        return Result.success();
    }

    @Operation(summary = "全部已读")
    @PostMapping("/read-all")
    public Result markAllRead() {
        messageMapper.markAllRead(CurrentHolder.getId(), receiverType());
        return Result.success();
    }
}
