CREATE TABLE cr_demo_data_config (
    id varchar(64) NOT NULL,
    name varchar(128) NOT NULL,
    enabled int NOT NULL,
    revision int NOT NULL,
    rule_json mediumtext NOT NULL,
    create_time datetime NOT NULL,
    update_time datetime NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8;

ALTER TABLE cr_demo_data_room ADD COLUMN config_id varchar(64) NULL;
CREATE INDEX idx_demo_data_room_config ON cr_demo_data_room (config_id);
