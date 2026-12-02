-- 预制规则只初始化一次；人员 ID 在运行时从中台组织/账号解析。
CREATE TABLE "cr_demo_data_preset" (
    "id" VARCHAR(64) NOT NULL PRIMARY KEY,
    "initialized" INT NOT NULL
);

INSERT INTO "cr_demo_data_preset" ("id", "initialized") VALUES ('preset-2026-cloud', 0);
INSERT INTO "cr_demo_data_preset" ("id", "initialized") VALUES ('preset-2026-new-network', 0);
