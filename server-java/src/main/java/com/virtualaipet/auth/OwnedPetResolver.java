package com.virtualaipet.auth;

import com.virtualaipet.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Enforces user_id + pet_no ownership at the HTTP boundary before any pet service is called. */
@Service
public class OwnedPetResolver {
    private final JdbcTemplate jdbc;
    public OwnedPetResolver(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public void require(long userId, String petNo) {
        boolean owned = !jdbc.query("SELECT id FROM pet WHERE user_id=? AND pet_no=? AND status=1", (rs, n) -> rs.getLong(1), userId, petNo).isEmpty();
        if (!owned) throw new ApiException(HttpStatus.FORBIDDEN, "无权访问这只宠物");
    }
    public void requireUserNo(long userId, String userNo) {
        boolean current = !jdbc.query("SELECT id FROM `user` WHERE id=? AND user_no=? AND status=1", (rs, n) -> rs.getLong(1), userId, userNo).isEmpty();
        if (!current) throw new ApiException(HttpStatus.FORBIDDEN, "不能为其他用户领养宠物");
    }
}
