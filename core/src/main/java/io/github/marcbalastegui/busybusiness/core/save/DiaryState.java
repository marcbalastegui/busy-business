package io.github.marcbalastegui.busybusiness.core.save;

import io.github.marcbalastegui.busybusiness.core.village.Diary;

import java.util.List;
import java.util.UUID;

/** A followed villager's diary, to save and load. */
public record DiaryState(UUID follower, UUID villager, int day, int start, long purse, boolean closed,
                         List<Diary.Entry> entries) {}
