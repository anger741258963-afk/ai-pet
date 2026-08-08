package com.virtualaipet.diary;

import com.virtualaipet.api.ApiException;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DiaryFavoriteService {
    private final JdbcTemplate jdbc;

    public DiaryFavoriteService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean isFavorite(String petNo, LocalDate diaryDate) {
        return !jdbc.query("""
            SELECT f.id
            FROM pet_diary_favorite f
            JOIN pet_diary d ON d.id=f.diary_id AND d.pet_id=f.pet_id
            JOIN pet p ON p.id=d.pet_id
            WHERE p.pet_no=? AND p.status=1 AND d.biz_date=?
            """, (rs, rowNum) -> rs.getLong(1), petNo, diaryDate).isEmpty();
    }

    @Transactional
    public FavoriteResult setFavorite(String petNo, LocalDate diaryDate, boolean favorite) {
        DiaryRef diary = requireDiary(petNo, diaryDate);
        if (favorite) {
            jdbc.update("""
                INSERT IGNORE INTO pet_diary_favorite (pet_id,diary_id,created_at)
                VALUES (?,?,NOW(3))
                """, diary.petId(), diary.diaryId());
        } else {
            jdbc.update("DELETE FROM pet_diary_favorite WHERE pet_id=? AND diary_id=?",
                diary.petId(), diary.diaryId());
        }
        return new FavoriteResult(diaryDate, favorite);
    }

    private DiaryRef requireDiary(String petNo, LocalDate diaryDate) {
        List<DiaryRef> values = jdbc.query("""
            SELECT d.id,p.id pet_id
            FROM pet_diary d JOIN pet p ON p.id=d.pet_id
            WHERE p.pet_no=? AND p.status=1 AND d.biz_date=?
            """, (rs, rowNum) -> new DiaryRef(rs.getLong("id"), rs.getLong("pet_id")), petNo, diaryDate);
        if (values.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "这篇日记不存在");
        }
        return values.getFirst();
    }

    public record FavoriteResult(LocalDate diaryDate, boolean favorite) {}
    private record DiaryRef(long diaryId, long petId) {}
}
