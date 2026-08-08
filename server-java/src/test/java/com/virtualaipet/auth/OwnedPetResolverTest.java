package com.virtualaipet.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.virtualaipet.api.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class OwnedPetResolverTest {
    @Test
    void crossUserPetAccessIsRejectedBeforeDiaryOperations() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());
        OwnedPetResolver resolver = new OwnedPetResolver(jdbc);

        assertThatThrownBy(() -> resolver.require(99L, "PET_OTHERS"))
            .isInstanceOfSatisfying(ApiException.class,
                failure -> assertThat(failure.status()).isEqualTo(HttpStatus.FORBIDDEN));
    }
}
