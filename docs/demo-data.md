# 首页实验权限与可配置演示数据

首页实验统计列表、对应人员明细、实验详情、报告及 PDF / DOCX 导出按登录人员参与关系过滤。教员、学员查看自己参与的实验，管理员和超级管理员查看全部；其余首页趋势、人数及得分榜单沿用全局统计。外部接口仍需原接口认证及有效登录凭据，查询参数和响应结构不变。

## 配置入口

从 2026-12-02 起，取消服务中固定的年度、月份及两位教员账号规则，改为读取数据库中的多份配置。造数用于演示数据，不代表实际训练、考核或真实操作；不创建、启动实验场景。

- 管理前端（MG）：系统管理 → 系统配置 → **造数配置**，点击进入独立页面 `/page/mg/admin/system-management/demo-data-config`。
- 支持新增、编辑、删除多份配置；每份配置有独立的启用状态，保存及启停无需重启 BC。只能由管理员或超级管理员操作，包括手动执行接口。
- 保存配置本身不生成业务记录；启用的配置参与后续定时补数，也可以点击“立即补数”。停用后，已提交的批次和已生成的记录保留，尚未执行的批次停止。编辑配置同样终止旧版本剩余批次，下一次按最新规则运行。
- 上线后默认没有配置，不再按旧代码中的硬编码规则自动新增数据。请先在界面配置实际需要的人员及时间范围。

## 配置与排期规则

| 配置项 | 规则 |
| --- | --- |
| 年月范围 | 多个 `YYYY-MM` 至 `YYYY-MM` 窗口，首尾月份都包含，可跨年。所有窗口取并集，重叠日期只计算一次 |
| 星期 | ISO 编号 1（周一）至 7（周日），多选，默认周一至周五 |
| 每日时段 | 多个 `HH:mm` 至 `HH:mm` 窗口，默认 08:00—11:30、14:40—17:40；重叠时段合并，不跨越不连续的时段，不允许跨天 |
| 学员 | 组织树中的学员叶子节点可独立勾选，父节点级联选中或取消子节点；保存具体学员 ID，不会自动把未来新加入组织的人员加入现有配置 |
| 教员 | 从具有“教员”角色的用户中单选，按用户 ID 关联，不再依赖登录账号写死 |
| 实验类型 | 七类实验多选；查询 `xd_template_category=1`、`business_type=3` 的实际实验模板，不包含科目训练或综合演训 |
| 完成次数 | 每份配置的全部年月窗口内，每名已选学员对每个选定类型下的具体实验模板完成一次，而不是每个窗口、每年或每月各一次 |

学员、教员均从 MP 用户服务获取；每次补数重新核对所选账号是否仍属于相应角色、是否可以查询到用户信息。无效教员导致该配置跳过，无效学员从当次任务中排除并记录提示，但不会隐式增加其他人。缺失学生任务、任务模板或拓扑摘要的模板跳过。

按配置 ID、模板 ID、学员 ID 的稳定散列从全部符合星期条件的日期中分配一日，同模板同日期的待补学员组成一场实验。排期包括将来日期，但只生成已经到期的部分。新增配置或修改日期范围后重新按新规则检查，不覆盖历史记录。

实验开始和结束均在一个允许的每日时段内：默认持续两小时，短于两小时的时段按其实际长度安排。发布、开始、提交、评估等关联记录时间也在实验起止时间内；不变更现有成绩生成口径。

## 执行及去重

保留 `template/src/main/resources/env/{dev,test,prod}/modules/ojj.properties` 中的 `ojj.demoDataEnabled=true` 部署总开关。每天 00:10 按 `TZ` 时区（默认 `Asia/Shanghai`）检查截至昨天的到期数据；手动补数采用相同截止规则。总开关关闭时，配置仍可管理，但不会生成数据。

原有记录（真实业务记录或历史演示记录）须同时满足以下条件，才可抵扣当前配置下的完成次数：

1. 同具体模板、实验类型和配置教员，且实验、训练记录已结束，日期、星期及起止时间均符合当前配置；
2. 学员在学员岗位中，指定教员在教员岗位中并负责相应训练记录；
3. 同一场实验的任务覆盖模板全部学员岗位任务并集，每项任务有已评估提交且状态为完成（成功或失败），并且有最终成绩。

不同场次的零散任务不拼成一次完整完成。符合条件的重叠配置可共享同一完成记录，不会仅因新增另一份配置而重复生成；不同教员或不重叠的配置窗口按各自范围检查。原有业务记录、提交和成绩保留。部分完成者另补完整实验。

同一模板、排期日为一个事务批次。先取得模板行锁，确保重叠配置即使被并发触发、分配到不同日期，也会在写入前串行检查整个配置窗口；随后锁定并核对配置启用状态和版本号。配置编辑、停用或删除待当前批次提交后生效，下一批次检测到版本变化立即停止。增量批次仍沿用 `cr_demo_data_run` 日期行锁及累计场次数：MySQL 使用 upsert，达梦使用 MERGE。失败整批回滚；一个配置失败不影响其他配置已经提交的数据。无缺口时不新增空成功标记。

## 生成内容与成绩

直接从模板生成已结束的业务记录，不依赖历史实验样本。各学员岗位的任务合并去重，统一到演示学员岗位，保留任务阶段名称并重映射任务 ID。实验、角色、任务、提交、评估、操作日志、成绩及训练记录保持关联。

综合成绩满分为 100，新增分数为 `round(clamp(75 + 10 × nextGaussian(), 0, 100))`，不强制每批达到精确均值和标准差。每项任务按该比例及自身满分取整，提交分和任务分相同，训练分保存实际任务得分之和；能力分保存为五项 0—5 整数，沿用训练/能力 30/70 权重字段。最终综合成绩沿用现有独立保存口径，首页、明细及报告读取同一值，旧成绩不重算。

课程关系按同模板、同学员已有课程归属去重继承，新增关系标记已完成。没有个人课程归属时仅补实验，不新建课程或成员关系。拓扑摘要保存为快照；不创建或启动真实场景、虚拟机或复盘场景。

## 接口与数据库迁移

统一前缀：`/cr/admin/xd_automatic`，BC 管理员认证。BC 的输入和输出字段遵循已有 snake_case JSON 规则。

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| GET | `/configs` | 所有配置、版本及累计生成场次数 |
| GET | `/options` | 可选学员/教员、服务端时区和部署总开关 |
| POST | `/configs` | 新增配置 |
| PUT | `/configs/{id}` | 编辑整份配置，携带当前 `revision` |
| PUT | `/configs/{id}/enabled` | 独立热启停，携带 `enabled`、`revision` |
| DELETE | `/configs/{id}?revision=...` | 删除配置，不删除业务演示数据 |
| POST | `/configs/{id}/run` | 立即执行该已启用配置 |
| GET | `/automatic` | 保留旧入口，执行所有已启用配置 |

每份配置使用独立 ID，`revision` 防止并发编辑覆盖；旧版本请求需刷新后重试。

保留既有 `V5.6.0.20261109.1__demo_data.sql`、`V5.6.0.20261110.1__annual_demo_data.sql`。MySQL（`bc`）及达梦（`bc_dm`）新增 `V5.6.0.20261202.1__demo_data_config.sql`：

- 新增 `cr_demo_data_config`，持久化名称、启用状态、配置版本、JSON 规则及创建/更新时间。
- `cr_demo_data_room` 新增可空 `config_id` 及索引，标识新实验的造数来源配置；旧记录和 `source_room_id` 保持原样。配置删除后仍保留来源 ID。
- `cr_demo_data_run` 继续记录日期及该日期所有演示场次，不作为“该配置已全部执行”的标记。

只读核对（不要据此把生成记录认定为真实训练）：

```sql
SELECT id, name, enabled, revision, create_time, update_time
FROM cr_demo_data_config ORDER BY create_time;

SELECT business_date, generated_count, create_time
FROM cr_demo_data_run ORDER BY business_date DESC;

SELECT demo.config_id, room.team_template_id, room.xd_type, demo.business_date,
       room.resource_id, record.user_id
FROM cr_demo_data_room demo
JOIN cr_team_room room ON room.resource_id = demo.room_id
JOIN cr_train_record record ON record.room_id = room.resource_id
ORDER BY demo.business_date, room.team_template_id;
```

## 本地验证

后端使用 Java 8，测试入口：

```sh
mvn -pl cr/team_train -am -Dtest=XdDemoDataIntegrationTest,XdDemoDataScheduleTest,TeamRoomReadPermissionTest,TeamRoomReportPermissionTest,XdStatisticsReadScopeTest -Dsurefire.failIfNoSpecifiedTests=false test
```

前端在 `xd_frontend/mg-web` 运行：

```sh
node --test tests/demo-data-config.test.cjs
yarn build
```

2026-12-02 本地结果：生产依赖声明保持不变，原 Maven 构建缺失定制日志依赖 `org.slf4j:slf4j-log4j12:1.7.28-cp1`。在隔离的临时 Maven 仓库使用公开日志依赖与仅供测试的 TraceIdContext 替代后，相关模块的 Java 8 构建通过，以上 5 个测试类共 66 项测试通过（0 失败、0 错误、0 跳过）。测试使用 MyBatis 与 H2 内存库、模拟用户和拓扑远程服务，覆盖配置增删改、热启停、跨年多窗口、周末/时段边界、历史抵扣、并发及事务、迁移和成绩/报告兼容。H2 不能替代现场 MySQL、达梦运行验证。

前端依赖通过仓库现有 Yarn 缓存离线安装，生产构建通过；4 项规则及组织树数据测试通过。实际构建产物在本地 Chromium 中使用模拟 MP/BC 接口验收，确认独立路由、默认值、跨年月多窗口、自定义每日时段、父子节点勾选/取消/回显、教员及实验类型选择、两份配置共存、编辑、运行中停用、重新启用及删除配置，未出现页面 JavaScript 错误。未连接现场环境、未部署、未执行现场迁移或实际造数。

正式打包依赖恢复：可从上一版 [BC 标准 WAR](https://github.com/jiangxizhanzhi/bc/releases/tag/bc-5.6.0-mission-isolation-20261114-f4e19a592) 的 `WEB-INF/lib/slf4j-log4j12-1.7.28-cp1.jar` 提取原定制日志 JAR 及其内置 Maven POM；原 WAR SHA-256 已按该发布附件核对，JAR SHA-256 为 `098c9817105afabcd3bc33d5af25f22b2b7a89bc5f8c6854e2f91f3cbf46d7cf`。打包时使用原依赖，不使用本地测试替代类。沿用上一版部署 WAR 的 `dev` 构建 profile，避免同时改变现场原有日志及系统配置。
