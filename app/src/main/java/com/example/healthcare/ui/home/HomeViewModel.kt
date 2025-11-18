package com.example.healthcare.ui.home

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.healthcare.data.model.Habit
import com.example.healthcare.data.model.Mood
import com.example.healthcare.data.repository.HealthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.util.*
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: HealthRepository
) : ViewModel() {

    private val _todayHabits = MutableLiveData<List<Habit>>()
    val todayHabits: LiveData<List<Habit>> = _todayHabits

    private val _waterIntake = MutableLiveData<Int>()
    val waterIntake: LiveData<Int> = _waterIntake

    private val _stepsCount = MutableLiveData<Int>()
    val stepsCount: LiveData<Int> = _stepsCount

    private val _isTrackingSteps = MutableLiveData<Boolean>(false)
    val isTrackingSteps: LiveData<Boolean> = _isTrackingSteps

    private val _navigateToHabits = MutableLiveData<Boolean>()
    val navigateToHabits: LiveData<Boolean> = _navigateToHabits

    private val _showMoodNoteDialog = MutableLiveData<Boolean>()
    val showMoodNoteDialog: LiveData<Boolean> = _showMoodNoteDialog

    init {
        // Observe all habits and filter for today
        viewModelScope.launch {
            repository.observeHabits().collect { all ->
                val todayList = filterToday(all)
                _todayHabits.postValue(todayList)
            }
        }
        // Load water and steps for today once on init
        loadWaterIntake()
        loadSteps()
    }

    private fun loadWaterIntake() {
        viewModelScope.launch {
            val dayKey = HealthRepository.dayKey()
            val ml = repository.getWaterForDay(dayKey) ?: 0
            _waterIntake.value = (ml / 500).coerceAtLeast(0)
        }
    }

    private fun loadSteps() {
        viewModelScope.launch {
            val dayKey = HealthRepository.dayKey()
            _stepsCount.value = repository.getStepsForDay(dayKey) ?: 0
        }
    }

    fun onAddWater() {
        val currentCups = _waterIntake.value ?: 0
        val newCups = currentCups + 1
        _waterIntake.value = newCups
        viewModelScope.launch {
            val dayKey = HealthRepository.dayKey()
            val ml = newCups * 500
            repository.upsertWaterForDay(dayKey, ml, goalMl = null)
            // Force update the LiveData to ensure UI updates
            _waterIntake.postValue(newCups)
        }
    }

    fun onRemoveWater() {
        val currentCups = _waterIntake.value ?: 0
        val newCups = (currentCups - 1).coerceAtLeast(0)
        _waterIntake.value = newCups
        viewModelScope.launch {
            val dayKey = HealthRepository.dayKey()
            val ml = newCups * 500
            repository.upsertWaterForDay(dayKey, ml, goalMl = null)
            // Force update the LiveData to ensure UI updates
            _waterIntake.postValue(newCups)
        }
    }

    fun onStepsToggle() {
        _isTrackingSteps.value = !(_isTrackingSteps.value ?: false)
        if (_isTrackingSteps.value == false) {
            // Save steps when stopping tracking
            val steps = _stepsCount.value ?: 0
            viewModelScope.launch {
                val dayKey = HealthRepository.dayKey()
                repository.upsertStepsForDay(dayKey, steps)
            }
        }
    }

    fun onStepsUpdated(steps: Int) {
        _stepsCount.value = steps
    }

    fun onHabitChecked(habit: Habit, isChecked: Boolean) {
        val currentHabits = _todayHabits.value?.toMutableList() ?: return
        val index = currentHabits.indexOfFirst { it.id == habit.id }
        if (index != -1) {
            val updatedHabit = habit.copy(isCompleted = isChecked)
            currentHabits[index] = updatedHabit
            _todayHabits.value = currentHabits
            viewModelScope.launch {
                repository.upsertHabits(currentHabits)
            }
        }
    }

    fun onViewAllHabits() {
        _navigateToHabits.value = true
        _navigateToHabits.value = false
    }

    fun onMoodSelected(mood: String) {
        _showMoodNoteDialog.value = true
    }

    fun onMoodNoteSubmitted(note: String, mood: String) {
        val moodEntry = Mood(
            id = UUID.randomUUID().toString(),
            mood = mood,
            note = note,
            timestamp = System.currentTimeMillis()
        )
        viewModelScope.launch {
            repository.saveMood(moodEntry)
            _showMoodNoteDialog.postValue(false)
        }
    }

    fun onMoodNoteCancelled() {
        _showMoodNoteDialog.value = false
    }

    private fun filterToday(habits: List<Habit>): List<Habit> {
        val calendar = Calendar.getInstance()
        val today = calendar.get(Calendar.DAY_OF_WEEK)
        // Convert Calendar.DAY_OF_WEEK (1=Sunday) to our repeatDays format (0=Sunday)
        val dayOfWeek = (today - 1) % 7
        return habits.filter { habit ->
            dayOfWeek in habit.repeatDays
        }.map { it.copy() } // Return a new list to ensure LiveData updates
    }
}
