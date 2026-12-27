package com.finova.category.dto;

import com.finova.category.entity.Category;

public record CategoryResponse(Long id, String name, String kind, String icon, String color, boolean isDefault) {

    public static CategoryResponse from(Category c) {
        return new CategoryResponse(c.getId(), c.getName(), c.getKind().name(), c.getIcon(), c.getColor(), c.isDefaultCategory());
    }
}
