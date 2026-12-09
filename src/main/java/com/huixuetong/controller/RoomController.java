package com.huixuetong.controller;

import com.huixuetong.mapper.RoomMapper;
import com.huixuetong.pojo.HxtRoom;
import com.huixuetong.pojo.Result;
import com.huixuetong.security.annotation.RequiresRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 教室主数据：排课的资源单位。
 * 读接口对所有登录用户开放（排课页、班级页要下拉），写接口仅管理员。
 */
@Slf4j
@RestController
@RequestMapping("/rooms")
@RequiredArgsConstructor
@Tag(name = "教室管理", description = "教室编号、楼栋、容量、类型的维护")
public class RoomController {

    private final RoomMapper roomMapper;

    @Operation(summary = "教室列表", description = "可按编号/楼栋关键字、类型、状态筛选；不传 status 返回全部")
    @GetMapping
    public Result list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) Integer roomType,
                       @RequestParam(required = false) Integer status) {
        return Result.success(roomMapper.list(keyword, roomType, status));
    }

    @Operation(summary = "可用教室", description = "排课页下拉用，只返回 status=1 的教室")
    @GetMapping("/available")
    public Result available() {
        return Result.success(roomMapper.list(null, null, 1));
    }

    @Operation(summary = "教室详情")
    @GetMapping("/{id}")
    public Result getById(@PathVariable Integer id) {
        HxtRoom room = roomMapper.getById(id);
        return room != null ? Result.success(room) : Result.error(404, "教室不存在");
    }

    @Operation(summary = "新增教室")
    @PostMapping
    @RequiresRole(value = {"ADMIN"}, description = "新增教室")
    public Result add(@RequestBody HxtRoom room) {
        String error = validate(room, null);
        if (error != null) {
            return Result.error(400, error);
        }
        roomMapper.insert(room);
        return Result.success(room);
    }

    @Operation(summary = "修改教室")
    @PutMapping
    @RequiresRole(value = {"ADMIN"}, description = "修改教室")
    public Result update(@RequestBody HxtRoom room) {
        if (room.getId() == null) {
            return Result.error(400, "教室 ID 不能为空");
        }
        String error = validate(room, room.getId());
        if (error != null) {
            return Result.error(400, error);
        }
        roomMapper.update(room);
        return Result.success(room);
    }

    @Operation(summary = "删除教室", description = "已被排课引用的教室不允许删除，可改为停用")
    @DeleteMapping("/{id}")
    @RequiresRole(value = {"ADMIN"}, description = "删除教室")
    public Result delete(@PathVariable Integer id) {
        int used = roomMapper.countSchedules(id);
        if (used > 0) {
            return Result.error(400, "该教室已被 " + used + " 条排课引用，请先删除相关排课或改为停用");
        }
        roomMapper.deleteById(id);
        return Result.success();
    }

    @Operation(summary = "批量删除教室")
    @DeleteMapping("/batch/{ids}")
    @RequiresRole(value = {"ADMIN"}, description = "批量删除教室")
    public Result deleteBatch(@PathVariable List<Integer> ids) {
        for (Integer id : ids) {
            int used = roomMapper.countSchedules(id);
            if (used > 0) {
                return Result.error(400, "教室 id=" + id + " 已被 " + used + " 条排课引用，请先处理排课");
            }
        }
        for (Integer id : ids) {
            roomMapper.deleteById(id);
        }
        return Result.success();
    }

    private String validate(HxtRoom room, Integer excludeId) {
        if (room.getCode() == null || room.getCode().trim().isEmpty()) {
            return "教室编号不能为空";
        }
        room.setCode(room.getCode().trim().toUpperCase());
        if (roomMapper.countByCode(room.getCode(), excludeId) > 0) {
            return "教室编号「" + room.getCode() + "」已存在";
        }
        if (room.getCapacity() == null || room.getCapacity() <= 0) {
            room.setCapacity(60);
        }
        if (room.getRoomType() == null) {
            room.setRoomType(1);
        }
        if (room.getStatus() == null) {
            room.setStatus(1);
        }
        return null;
    }
}
