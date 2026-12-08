package com.muhammadfadhil0.calories.ui.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.util.Calendar
import android.graphics.BitmapFactory
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import com.muhammadfadhil0.calories.data.AppDatabase
import com.muhammadfadhil0.calories.data.FoodEntry
import com.muhammadfadhil0.calories.data.MEAL_TYPES
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.ui.components.CalorieBarChart
import com.muhammadfadhil0.calories.ui.components.CalorieSummary
import com.muhammadfadhil0.calories.ui.components.DayCalories
import com.muhammadfadhil0.calories.ui.components.HomeMainBottomSheet
import com.muhammadfadhil0.calories.ui.components.Meal
import com.muhammadfadhil0.calories.ui.components.Food
import com.muhammadfadhil0.calories.ui.components.MealList
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import kotlin.math.roundToInt
import com.muhammadfadhil0.calories.ui.components.DateStrip
import com.muhammadfadhil0.calories.ui.components.todayMillis
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

@Composable
fun Home(name: String, modifier: Modifier = Modifier, bottomPadding: Dp = 0.dp) {
    var selectedDate by rememberSaveable { mutableLongStateOf(todayMillis()) }
    val meals = mealsFor(selectedDate)

    Column(modifier = modifier.fillMaxSize()) {
        Spacer(modifier = Modifier.height(16.dp))
        DateStrip(selectedDate = selectedDate, onDateSelected = { selectedDate = it })

        CalorieSummary(
            consumed = meals.sumOf { meal -> meal.items.sumOf { it.kcal } },
            goal = 2000,
            modifier = Modifier.padding(horizontal = 24.dp)
        )

        // Gap pushes the collapsed sheet lower; maxExpand grows by the same amount so the open height is unchanged.
        val sheetGap = 40.dp
        Spacer(modifier = Modifier.height(sheetGap))

        HomeMainBottomSheet(
            modifier = Modifier.weight(1f),
            bottomPadding = bottomPadding,
            maxExpand = 200.dp + sheetGap
        ) {
            val days = lastSevenDays()
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                CalorieBarChart(days = days, goal = 2000, modifier = Modifier.padding(16.dp))
            }

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = { /* TODO: open analysis */ },
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape
            ) {
                Text("Buka Analisis Anda")
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(16.dp))

            WeekSummary(days = days, goal = 2000)
            Spacer(Modifier.height(24.dp))

            MealList(meals = meals)
        }
    }
}

/** Saved scans for the day starting at [dayStart], grouped into the fixed meal order. Photos decode off the main thread. */
@Composable
private fun mealsFor(dayStart: Long): List<Meal> {
    val entries = entriesBetween(dayStart, addDays(dayStart, 1))
    val emptyMeals = MEAL_TYPES.map { Meal(it, emptyList()) }
    val meals by produceState(emptyMeals, entries) {
        value = withContext(Dispatchers.IO) {
            MEAL_TYPES.map { type ->
                Meal(type, entries.filter { it.mealType == type }.map { Food(it.name, it.kcal, loadThumbnail(it.photoPath)) })
            }
        }
    }
    return meals
}

/** Daily totals for the last 7 days ending today; label is the day of month. */
@Composable
private fun lastSevenDays(): List<DayCalories> {
    val today = todayMillis()
    val starts = (-6..0).map { addDays(today, it) }
    val entries = entriesBetween(starts.first(), addDays(today, 1))
    return remember(entries) {
        starts.map { start ->
            val end = addDays(start, 1)
            DayCalories(
                Calendar.getInstance().apply { timeInMillis = start }.get(Calendar.DAY_OF_MONTH).toString(),
                entries.filter { it.eatenAt in start until end }.sumOf { it.kcal }
            )
        }
    }
}

@Composable
private fun entriesBetween(start: Long, end: Long): List<FoodEntry> {
    val context = LocalContext.current
    val inPreview = LocalInspectionMode.current
    val entries by remember(start, end) {
        if (inPreview) flowOf(emptyList()) else AppDatabase.get(context).foodDao().forDay(start, end)
    }.collectAsState(initial = emptyList())
    return entries
}

// Calendar, not +24h, so DST days still land on midnight.
private fun addDays(millis: Long, days: Int) =
    Calendar.getInstance().apply { timeInMillis = millis; add(Calendar.DAY_OF_YEAR, days) }.timeInMillis

private fun loadThumbnail(path: String) =
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap()

@Composable
private fun WeekSummary(days: List<DayCalories>, goal: Int) {
    // Days with nothing logged are skipped so they don't drag the average down or count toward the streak.
    val average = days.filter { it.kcal > 0 }.map { it.kcal }.average().takeIf { !it.isNaN() }?.roundToInt() ?: 0
    // Consecutive logged days within goal, counting back from today (the last entry).
    val streak = days.takeLastWhile { it.kcal in 1..goal }.size

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = "Avg $average kcal/day",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "$streak-day streak",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HomePreview() {
    CaloriesTheme(dynamicColor = false) {
        Home("Android")
    }
}
