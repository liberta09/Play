.headers on
.mode list
.separator " | "
DROP VIEW IF EXISTS temp.r;
CREATE TEMP VIEW r AS
SELECT id, tmdbId, type, season, episode, positionMs, durationMs, lastWatchedAt, title,
  CASE WHEN tmdbId > 0 THEN type || ':' || tmdbId ELSE type || ':p:' || IFNULL(pluginId,'') || ':' || COALESCE(contentUrl, dataUrl, title) END AS k,
  CASE WHEN positionMs * 100 > durationMs * 90 THEN durationMs ELSE MIN(MAX(positionMs, 0), durationMs) END AS w,
  CAST(strftime('%m', lastWatchedAt / 1000, 'unixepoch', 'localtime') AS INTEGER) AS ay
FROM watch_history
WHERE userId = 'legacy-user' AND profileId = 'default'
  AND strftime('%Y', lastWatchedAt / 1000, 'unixepoch', 'localtime') = '2026'
  AND durationMs > 0 AND NOT (tmdbId <= 0 AND type = 'Tv' AND season <= 0 AND episode <= 0);
SELECT '== Satirlar (2026, profil default)';
SELECT id, type, tmdbId, season, episode, positionMs, durationMs, w AS izlemeMs, datetime(lastWatchedAt/1000,'unixepoch','localtime') AS zaman, title FROM r ORDER BY lastWatchedAt;
SELECT '== 1. Toplam';
SELECT COUNT(*) AS satir, SUM(w) AS toplamMs, ROUND(SUM(w) / 3600000.0, 2) AS saat, (SUM(w) + 1800000) / 3600000 AS gosterilenSaat FROM r;
SELECT '== 2. Bitirilen film';
SELECT COUNT(*) AS bitirilenFilm FROM r WHERE type = 'Movie' AND positionMs * 100 > durationMs * 90;
SELECT '== 3. Dizi ve bolum';
SELECT COUNT(DISTINCT k) AS dizi, COUNT(*) AS bolum FROM r WHERE type = 'Tv';
SELECT '== 4. En cok bolumu izlenen dizi';
SELECT k, (SELECT title FROM r r2 WHERE r2.k = r.k ORDER BY lastWatchedAt DESC, id DESC LIMIT 1) AS ad, COUNT(*) AS bolum, SUM(w) AS ms FROM r WHERE type = 'Tv' GROUP BY k ORDER BY bolum DESC, ms DESC, LOWER(ad), k LIMIT 3;
SELECT '== 5. En cok vakit (ilk 3)';
SELECT k, (SELECT title FROM r r2 WHERE r2.k = r.k ORDER BY lastWatchedAt DESC, id DESC LIMIT 1) AS ad, SUM(w) AS ms, ROUND(SUM(w)/3600000.0,2) AS saat FROM r GROUP BY k ORDER BY ms DESC, LOWER(ad), k LIMIT 5;
SELECT '== 6. Aylara gore';
SELECT ay, SUM(w) AS ms, ROUND(SUM(w)/3600000.0,2) AS saat FROM r GROUP BY ay ORDER BY ms DESC, ay;
