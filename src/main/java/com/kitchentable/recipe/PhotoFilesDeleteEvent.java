package com.kitchentable.recipe;

import java.util.List;

public record PhotoFilesDeleteEvent(List<String> storedFileNames) {
}
