package com.cyberpeace.cr.teamtrain.controller.req;

import io.swagger.annotations.ApiModelProperty;
import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;

/**
 * 综合演训状态变更请求。旧客户端可不传目标状态。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class TeamTrainingStatusReq extends ResourceIdReq {

	@ApiModelProperty("目标训练状态：1 开始，2 结束；为空时按旧版逻辑切换")
	@Min(1)
	@Max(2)
	private Integer trainingStatus;
}
