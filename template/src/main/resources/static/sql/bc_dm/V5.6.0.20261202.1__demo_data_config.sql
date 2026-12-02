CREATE TABLE "cr_demo_data_config" (
    "id" VARCHAR(64) NOT NULL PRIMARY KEY,
    "name" VARCHAR(128) NOT NULL,
    "enabled" INT NOT NULL,
    "revision" INT NOT NULL,
    "rule_json" CLOB NOT NULL,
    "create_time" TIMESTAMP NOT NULL,
    "update_time" TIMESTAMP NOT NULL
);

ALTER TABLE "cr_demo_data_room" ADD "config_id" VARCHAR(64) NULL;
CREATE INDEX "idx_demo_data_room_config" ON "cr_demo_data_room" ("config_id");
