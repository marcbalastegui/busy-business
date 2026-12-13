package io.github.marcbalastegui.busybusiness.core.save;

import io.github.marcbalastegui.busybusiness.core.cashbook.DayPage;
import io.github.marcbalastegui.busybusiness.core.cashbook.WeekSummary;

import java.util.List;
import java.util.UUID;

/**
 * A company's cash book, as saved with the world (DESIGN.md 4.9): its pages are plain data already.
 *
 * @param leftToday the accountant left today: tonight's page is still full (missing in older saves: false)
 */
public record CashBookState(UUID company, int startDay, boolean accountant, List<DayPage> pages,
                            List<WeekSummary> summaries, int pagesWritten, boolean leftToday) {}
