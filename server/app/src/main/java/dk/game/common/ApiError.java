package dk.game.common;

import java.util.List;

/** Error body for every failed API call. {@code code} is a translation key; {@code fields} lists invalid inputs. */
public record ApiError(String code, List<FieldError> fields) {

    public record FieldError(String field, String code) {
    }

    public static ApiError of(String code) {
        return new ApiError(code, List.of());
    }
}
