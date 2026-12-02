package com.cyberpeace.cr.teamtrain.controller;

import com.cyberpeace.common.model.BaseRsp;
import com.cyberpeace.common.model.user.UserInfo;
import com.cyberpeace.common.model.user.UserInfoContext;
import com.cyberpeace.cr.teamtrain.service.XdAutomaticDataService;
import com.cyberpeace.cr.teamtrain.service.XdDemoDataConfigService;
import com.cyberpeace.cr.teamtrain.service.XdDemoDataPresetService;
import com.cyberpeace.cr.teamtrain.service.bo.XdDemoDataConfig;
import com.cyberpeace.cr.teamtrain.service.bo.XdDemoDataOptions;
import com.cyberpeace.cr.teamtrain.service.bo.XdDemoDataRunResult;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import lombok.Data;
import org.apache.shiro.authz.UnauthorizedException;
import org.apache.shiro.authz.annotation.RequiresAuthentication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Api(tags = "实验演示数据配置")
@RestController
@RequestMapping("/cr/admin/xd_automatic")
@RequiresAuthentication
@Slf4j
public class XdAutomaticDataController {

    @Autowired
    private XdAutomaticDataService xdAutomaticDataService;
    @Autowired
    private XdDemoDataConfigService configService;
    @Autowired
    private XdDemoDataPresetService presetService;

    @GetMapping("/automatic")
    @ApiOperation("补齐全部已启用配置的演示数据")
    public BaseRsp<Boolean> automatic() {
        requireAdmin();
        log.info("XdAutomaticDataController.automatic begin.");
        xdAutomaticDataService.automatic();
        return new BaseRsp<>(true);
    }

    @GetMapping("/configs")
    @ApiOperation("造数配置列表")
    public BaseRsp<List<XdDemoDataConfig>> list() {
        requireAdmin();
        presetService.initializePresets();
        return new BaseRsp<>(configService.list());
    }

    @GetMapping("/options")
    @ApiOperation("可选学员及教员")
    public BaseRsp<XdDemoDataOptions> options() {
        requireAdmin();
        return new BaseRsp<>(configService.options());
    }

    @PostMapping("/configs")
    @ApiOperation("新增造数配置")
    public BaseRsp<XdDemoDataConfig> create(@RequestBody XdDemoDataConfig config) {
        requireAdmin();
        return new BaseRsp<>(configService.create(config));
    }

    @PutMapping("/configs/{id}")
    @ApiOperation("修改造数配置")
    public BaseRsp<XdDemoDataConfig> update(@PathVariable String id, @RequestBody XdDemoDataConfig config) {
        requireAdmin();
        return new BaseRsp<>(configService.update(id, config));
    }

    @PutMapping("/configs/{id}/enabled")
    @ApiOperation("热启停造数配置")
    public BaseRsp<XdDemoDataConfig> updateEnabled(@PathVariable String id, @RequestBody EnabledRequest request) {
        requireAdmin();
        return new BaseRsp<>(configService.updateEnabled(id, request.getEnabled(), request.getRevision()));
    }

    @DeleteMapping("/configs/{id}")
    @ApiOperation("删除配置（保留已生成数据）")
    public BaseRsp<Boolean> delete(@PathVariable String id, @RequestParam Integer revision) {
        requireAdmin();
        configService.delete(id, revision);
        return new BaseRsp<>(true);
    }

    @PostMapping("/configs/{id}/run")
    @ApiOperation("立即补齐指定配置截至昨天的演示数据")
    public BaseRsp<XdDemoDataRunResult> run(@PathVariable String id) {
        requireAdmin();
        return new BaseRsp<>(xdAutomaticDataService.runConfig(id));
    }

    private void requireAdmin() {
        UserInfo user = UserInfoContext.getUserContext();
        if (user == null || (!user.isAdmin() && !user.isSuperuser())) {
            throw new UnauthorizedException();
        }
    }

    @Data
    public static class EnabledRequest {
        private Boolean enabled;
        private Integer revision;
    }
}
