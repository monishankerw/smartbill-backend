package com.smartbill.common.web;

import com.smartbill.common.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SortParserTest {

    private static final Map<String, String> ALLOWED = Map.of("name", "name", "createdAt", "createdAt", "price", "sellingPrice");

    @Test
    void parsesFieldsDirectionsAndAliases() {
        Sort sort = SortParser.parse(List.of("createdAt,desc", "price"), ALLOWED, Sort.by("name"));
        assertThat(sort.getOrderFor("createdAt").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(sort.getOrderFor("sellingPrice").getDirection()).isEqualTo(Sort.Direction.ASC);
        assertThat(SortParser.parse(null, ALLOWED, Sort.by("name"))).isEqualTo(Sort.by("name"));
    }

    @Test
    void rejectsUnknownFieldsAndDirections() {
        assertThatThrownBy(() -> SortParser.parse(List.of("password"), ALLOWED, Sort.unsorted()))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> SortParser.parse(List.of("name,sideways"), ALLOWED, Sort.unsorted()))
                .isInstanceOf(ValidationException.class);
    }
}
