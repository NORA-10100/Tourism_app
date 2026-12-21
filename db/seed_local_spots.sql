-- デモローカルスポットの名前ベース投入・更新スクリプト。
-- 既存行があればローカルスポットとして更新し、なければ投入します。
-- 値は SpotDemoDataInitializer に既にあるデモ値だけを使用します。

MERGE INTO spots t
USING (
    SELECT '{"ja":"斎場御嶽","en":"Sefa Utaki"}' AS name,
           '斎場御嶽' AS name_ja, '文化' AS category, '南城市' AS area,
           26.174400 AS latitude, 127.826900 AS longitude,
           '9:00-17:30' AS business_hours,
           '那覇バスターミナルからバスで約1時間' AS access_info,
           40 AS crowd_score, 4.1 AS review_score
    FROM dual
) s
ON (INSTR(t.name, '"ja":"' || s.name_ja || '"') > 0)
WHEN MATCHED THEN UPDATE SET
    t.category = s.category, t.spot_type = 'local', t.area = s.area,
    t.delete_flag = 0,
    t.latitude = s.latitude, t.longitude = s.longitude,
    t.business_hours = s.business_hours, t.access_info = s.access_info,
    t.crowd_score = s.crowd_score, t.review_score = s.review_score
WHEN NOT MATCHED THEN INSERT
    (name, category, spot_type, environment_type, area, latitude, longitude,
     business_hours, access_info, crowd_score, review_score, delete_flag)
VALUES
    (s.name, s.category, 'local', 'outdoor', s.area, s.latitude, s.longitude,
     s.business_hours, s.access_info, s.crowd_score, s.review_score, 0);

MERGE INTO spots t
USING (
    SELECT '{"ja":"古宇利島","en":"Kouri Island"}' AS name,
           '古宇利島' AS name_ja, '自然' AS category, '今帰仁村' AS area,
           26.696800 AS latitude, 128.024000 AS longitude,
           '24時間' AS business_hours,
           '那覇空港から車で約1時間45分' AS access_info,
           35 AS crowd_score, 4.5 AS review_score
    FROM dual
) s
ON (INSTR(t.name, '"ja":"' || s.name_ja || '"') > 0)
WHEN MATCHED THEN UPDATE SET
    t.category = s.category, t.spot_type = 'local', t.area = s.area,
    t.delete_flag = 0,
    t.latitude = s.latitude, t.longitude = s.longitude,
    t.business_hours = s.business_hours, t.access_info = s.access_info,
    t.crowd_score = s.crowd_score, t.review_score = s.review_score
WHEN NOT MATCHED THEN INSERT
    (name, category, spot_type, environment_type, area, latitude, longitude,
     business_hours, access_info, crowd_score, review_score, delete_flag)
VALUES
    (s.name, s.category, 'local', 'outdoor', s.area, s.latitude, s.longitude,
     s.business_hours, s.access_info, s.crowd_score, s.review_score, 0);

MERGE INTO spots t
USING (
    SELECT '{"ja":"備瀬のフクギ並木","en":"Bise Fukugi Tree Road"}' AS name,
           '備瀬のフクギ並木' AS name_ja, '自然' AS category, '本部町' AS area,
           26.705000 AS latitude, 127.879000 AS longitude,
           '24時間' AS business_hours,
           '沖縄美ら海水族館から徒歩約10分' AS access_info,
           30 AS crowd_score, 4.4 AS review_score
    FROM dual
) s
ON (INSTR(t.name, '"ja":"' || s.name_ja || '"') > 0)
WHEN MATCHED THEN UPDATE SET
    t.category = s.category, t.spot_type = 'local', t.area = s.area,
    t.delete_flag = 0,
    t.latitude = s.latitude, t.longitude = s.longitude,
    t.business_hours = s.business_hours, t.access_info = s.access_info,
    t.crowd_score = s.crowd_score, t.review_score = s.review_score
WHEN NOT MATCHED THEN INSERT
    (name, category, spot_type, environment_type, area, latitude, longitude,
     business_hours, access_info, crowd_score, review_score, delete_flag)
VALUES
    (s.name, s.category, 'local', 'outdoor', s.area, s.latitude, s.longitude,
     s.business_hours, s.access_info, s.crowd_score, s.review_score, 0);

MERGE INTO spots t
USING (
    SELECT '{"ja":"やちむんの里","en":"Yachimun no Sato"}' AS name,
           'やちむんの里' AS name_ja, '体験' AS category, '読谷村' AS area,
           26.402000 AS latitude, 127.744000 AS longitude,
           '9:00-18:00' AS business_hours,
           '那覇空港から車で約1時間' AS access_info,
           20 AS crowd_score, 4.5 AS review_score
    FROM dual
) s
ON (INSTR(t.name, '"ja":"' || s.name_ja || '"') > 0)
WHEN MATCHED THEN UPDATE SET
    t.category = s.category, t.spot_type = 'local', t.area = s.area,
    t.delete_flag = 0,
    t.latitude = s.latitude, t.longitude = s.longitude,
    t.business_hours = s.business_hours, t.access_info = s.access_info,
    t.crowd_score = s.crowd_score, t.review_score = s.review_score
WHEN NOT MATCHED THEN INSERT
    (name, category, spot_type, environment_type, area, latitude, longitude,
     business_hours, access_info, crowd_score, review_score, delete_flag)
VALUES
    (s.name, s.category, 'local', 'outdoor', s.area, s.latitude, s.longitude,
     s.business_hours, s.access_info, s.crowd_score, s.review_score, 0);
