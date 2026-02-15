package com.example.testapp_001

import android.app.DatePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Calendar

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val DarkColors = darkColorScheme(
            primary = Color(0xFF4CAF50),
            background = Color(0xFF0F2027),
            surface = Color(0xFF1F2A33),
            onPrimary = Color.Black,
            onBackground = Color.White,
            onSurface = Color.White
        )

        setContent {
            MaterialTheme(
                colorScheme = DarkColors
            ) {
                App()
            }
        }
    }
}

// ---------- МОДЕЛИ ----------

enum class MuscleGroup(val title: String) {
    CHEST("Грудь"),
    BACK("Спина"),
    LEGS("Ноги"),
    SHOULDERS("Плечи"),
    ARMS("Руки"),
    CORE("Пресс"),
    OTHER("Другое")
}

data class Exercise(
    val id: Int,
    val name: String,
    val muscleGroup: MuscleGroup
)

data class WorkoutExercise(
    val id: Int,
    val exercise: Exercise,
    val sets: Int,
    val reps: Int
)

data class Workout(
    val id: Int,
    val date: LocalDate,
    val exercises: List<WorkoutExercise> = emptyList(),
    val isCompleted: Boolean = false
)
// ---------- STATE ----------

class WorkoutState(
    private val db: AppDatabase
) {

    var exercises by mutableStateOf<List<Exercise>>(emptyList())
        private set

    var workouts by mutableStateOf<List<Workout>>(emptyList())
        private set

    init {
        seedIfEmpty()
        reload()
    }

    private fun seedIfEmpty() {
        val dao = db.exerciseDao()
        if (dao.getAll().isNotEmpty()) return

        listOf(
            ExerciseEntity(name = "Жим лёжа", muscleGroup = MuscleGroup.CHEST.name),
            ExerciseEntity(name = "Отжимания", muscleGroup = MuscleGroup.CHEST.name),
            ExerciseEntity(name = "Подтягивания", muscleGroup = MuscleGroup.BACK.name),
            ExerciseEntity(name = "Тяга в наклоне", muscleGroup = MuscleGroup.BACK.name),
            ExerciseEntity(name = "Приседания", muscleGroup = MuscleGroup.LEGS.name),
            ExerciseEntity(name = "Выпады", muscleGroup = MuscleGroup.LEGS.name),
            ExerciseEntity(name = "Планка", muscleGroup = MuscleGroup.CORE.name)
        ).forEach { dao.insert(it) }
    }

    private fun reload() {
        val exerciseEntities = db.exerciseDao().getAll()
        val workoutEntities = db.workoutDao().getAll()
        val workoutExerciseEntities = db.workoutExerciseDao().getAll()

        val exerciseMap = exerciseEntities.associateBy { it.id }

        exercises = exerciseEntities.mapNotNull { it.toDomain() }

        workouts = workoutEntities.map { w ->
            val items = workoutExerciseEntities.filter { it.workoutId == w.id }
            Workout(
                id = w.id,
                date = LocalDate.ofEpochDay(w.dateEpochDay),
                isCompleted = w.isCompleted,
                exercises = items.mapNotNull { we ->
                    val ex = exerciseMap[we.exerciseId]?.toDomain() ?: return@mapNotNull null
                    WorkoutExercise(we.id, ex, we.sets, we.reps)
                }
            )
        }
    }

    fun addCustomExercise(name: String, group: MuscleGroup) {
        if (name.isBlank()) return
        db.exerciseDao().insert(ExerciseEntity(name = name.trim(), muscleGroup = group.name))
        reload()
    }

    fun deleteExerciseFromCatalog(exerciseId: Int) {
        db.workoutExerciseDao().deleteByExerciseId(exerciseId)
        db.exerciseDao().deleteById(exerciseId)
        reload()
    }

    fun getOrCreateWorkout(date: LocalDate): Workout {
        val epoch = date.toEpochDay()
        val dao = db.workoutDao()
        val existing = dao.findByDate(epoch)
        val id = existing?.id ?: dao.insert(
            WorkoutEntity(dateEpochDay = epoch, isCompleted = false)
        ).toInt()
        reload()
        return workouts.first { it.id == id }
    }

    fun addExerciseToWorkout(workoutId: Int, exercise: Exercise, sets: Int, reps: Int) {
        db.workoutExerciseDao().insert(
            WorkoutExerciseEntity(workoutId = workoutId, exerciseId = exercise.id, sets = sets, reps = reps)
        )
        reload()
    }

    fun deleteWorkoutExercise(id: Int) {
        db.workoutExerciseDao().deleteById(id)
        reload()
    }

    fun toggleWorkoutCompleted(workoutId: Int) {
        val dao = db.workoutDao()
        val w = dao.findById(workoutId) ?: return
        dao.update(w.copy(isCompleted = !w.isCompleted))
        reload()
    }
}

private fun ExerciseEntity.toDomain(): Exercise? =
    runCatching { MuscleGroup.valueOf(muscleGroup) }
        .getOrNull()
        ?.let { Exercise(id, name, it) }
// ---------- НАВИГАЦИЯ ----------

sealed class Screen {
    data object Home : Screen()
    data object Plan : Screen()
    data class WorkoutDetails(val id: Int) : Screen()
    data object Exercises : Screen()
    data object Stats : Screen()
}

@Composable
fun App() {
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    val context = LocalContext.current
    val state = remember { WorkoutState(AppDatabase.getInstance(context)) }

    val background = Brush.verticalGradient(
        listOf(Color(0xFF0F2027), Color(0xFF203A43), Color(0xFF2C5364))
    )

    Surface(
        modifier = Modifier.fillMaxSize().background(background),
        color = Color.Transparent
    ) {
        when (val s = screen) {
            Screen.Home -> HomeScreen(
                onPlan = { screen = Screen.Plan },
                onExercises = { screen = Screen.Exercises },
                onStats = { screen = Screen.Stats }
            )

            Screen.Plan -> PlanWorkoutScreen(
                state,
                onBack = { screen = Screen.Home },
                onOpen = { screen = Screen.WorkoutDetails(it) }
            )

            is Screen.WorkoutDetails -> WorkoutDetailsScreen(
                state,
                s.id,
                onBack = { screen = Screen.Plan }
            )

            Screen.Exercises -> ExerciseCatalogScreen(
                state,
                onBack = { screen = Screen.Home }
            )

            Screen.Stats -> StatsScreen(
                state,
                onBack = { screen = Screen.Home },
                onOpenWorkout = { screen = Screen.WorkoutDetails(it) }
            )
        }
    }
}
@Composable
fun HomeScreen(onPlan: () -> Unit, onExercises: () -> Unit, onStats: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Трекер тренировок", color = Color.White, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(24.dp))
        Button(onPlan, Modifier.fillMaxWidth()) { Text("Запланировать тренировку") }
        Spacer(Modifier.height(12.dp))
        Button(onExercises, Modifier.fillMaxWidth()) { Text("Упражнения") }
        Spacer(Modifier.height(12.dp))
        Button(onStats, Modifier.fillMaxWidth()) { Text("Статистика") }
    }
}

@Composable
fun PlanWorkoutScreen(
    state: WorkoutState,
    onBack: () -> Unit,
    onOpen: (Int) -> Unit
) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        TextButton(onBack) { Text("Назад") }

        Button(onClick = {
            val c = Calendar.getInstance()
            DatePickerDialog(
                ctx,
                { _, y, m, d ->
                    val w = state.getOrCreateWorkout(LocalDate.of(y, m + 1, d))
                    onOpen(w.id)
                },
                c.get(Calendar.YEAR),
                c.get(Calendar.MONTH),
                c.get(Calendar.DAY_OF_MONTH)
            ).show()
        }) { Text("Добавить тренировку") }

        LazyColumn {
            items(state.workouts.sortedBy { it.date }) {
                WorkoutCard(it) { onOpen(it.id) }
            }
        }
    }
}

@Composable
fun WorkoutCard(workout: Workout, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(4.dp).clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1F2A33))
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(workout.date.toString(), color = Color.White)
            Text(if (workout.isCompleted) "Проведена" else "Запланирована")
        }
    }
}
@Composable
fun ExerciseCatalogScreen(
    state: WorkoutState,
    onBack: () -> Unit
) {
    var group by remember { mutableStateOf<MuscleGroup?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    val list = group?.let { g ->
        state.exercises.filter { it.muscleGroup == g }
    } ?: state.exercises

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(2.dp)
    ) {

        // Верхняя панель
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) {
                Text("Назад")
            }

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = "Упражнения",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Spacer(Modifier.height(12.dp))

        // Кнопка добавить — только во вкладке "Все"
        //if (group == null) {
            Button(
                onClick = { showAdd = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Добавить упражнение")
            }

            Spacer(Modifier.height(12.dp))
        //}

        // Фильтры групп
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Все",
                modifier = Modifier
                    .clickable { group = null }
                    .padding(6.dp),
                color = if (group == null)
                    MaterialTheme.colorScheme.primary
                else
                    MaterialTheme.colorScheme.onBackground
            )

            MuscleGroup.values().forEach { mg ->
                Text(
                    text = mg.title,
                    modifier = Modifier
                        .clickable { group = mg }
                        .padding(6.dp),
                    color = if (group == mg)
                        MaterialTheme.colorScheme.primary
                    else
                        MaterialTheme.colorScheme.onBackground
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Список упражнений
        LazyColumn {
            items(list) { ex ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(Modifier.padding(8.dp)) {

                        Text(
                            text = ex.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Text(
                            text = ex.muscleGroup.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.LightGray
                        )

                        Spacer(Modifier.height(4.dp))

                        TextButton(
                            onClick = {
                                state.deleteExerciseFromCatalog(ex.id)
                            }
                        ) {
                            Text(
                                "Удалить",
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddExerciseDialog(
            onDismiss = { showAdd = false },
            onAdd = { name, g ->
                state.addCustomExercise(name, g)
                showAdd = false
            }
        )
    }
}


@Composable
fun StatsScreen(
    state: WorkoutState,
    onBack: () -> Unit,
    onOpenWorkout: (Int) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        TextButton(onBack) { Text("Назад") }

        LazyColumn {
            items(state.workouts.sortedByDescending { it.date }) { w ->
                WorkoutCard(w) { onOpenWorkout(w.id) }
            }
        }
    }
}

@Composable
fun WorkoutDetailsScreen(
    state: WorkoutState,
    workoutId: Int,
    onBack: () -> Unit
) {
    val workout = state.workouts.find { it.id == workoutId }

    if (workout == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Тренировка не найдена", color = Color.White)
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onBack) {
                Text("Назад")
            }
        }
        return
    }

    var selectedExercise by remember { mutableStateOf<Exercise?>(null) }
    var setsText by remember { mutableStateOf("3") }
    var repsText by remember { mutableStateOf("10") }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
    ) {
        TextButton(onClick = onBack) {
            Text("Назад")
        }

        Spacer(Modifier.height(8.dp))

        Text(
            text = workout.date.toString(),
            color = Color.White,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(8.dp))

        Button(
            onClick = {
                state.toggleWorkoutCompleted(workoutId)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (workout.isCompleted)
                    "Отметить как запланированную"
                else
                    "Отметить как проведённую"
            )
        }

        Spacer(Modifier.height(16.dp))

        Text("Добавить упражнение", color = Color.White)

        Spacer(Modifier.height(8.dp))

        LazyColumn {
            items(state.exercises) { ex ->
                Text(
                    text = ex.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedExercise = ex }
                        .padding(4.dp),
                    color = if (selectedExercise == ex) Color.Green else Color.White
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row {
            OutlinedTextField(
                value = setsText,
                onValueChange = { setsText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Подходы") },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(
                value = repsText,
                onValueChange = { repsText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Повторения") },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(8.dp))

        Button(
            onClick = {
                val ex = selectedExercise ?: return@Button
                val sets = setsText.toIntOrNull() ?: return@Button
                val reps = repsText.toIntOrNull() ?: return@Button
                state.addExerciseToWorkout(workoutId, ex, sets, reps)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Добавить")
        }

        Spacer(Modifier.height(16.dp))

        Text("Упражнения:", color = Color.White)

        Spacer(Modifier.height(8.dp))

        LazyColumn {
            items(workout.exercises) { we ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(4.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1F2A33))
                ) {
                    Column(Modifier.padding(8.dp)) {
                        Text(we.exercise.name, color = Color.White)
                        Text("${we.sets} x ${we.reps}", color = Color.LightGray)

                        TextButton(onClick = {
                            state.deleteWorkoutExercise(we.id)
                        }) {
                            Text("Удалить")
                        }
                    }
                }
            }
        }
    }
}
@Composable
fun AddExerciseDialog(
    onDismiss: () -> Unit,
    onAdd: (String, MuscleGroup) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf(MuscleGroup.CHEST) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новое упражнение") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название") }
                )

                Spacer(Modifier.height(12.dp))

                Text("Группа мышц:")

                Spacer(Modifier.height(8.dp))

                MuscleGroup.values().forEach { group ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedGroup = group }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (group == selectedGroup) "●" else "○",
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Text(group.title)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onAdd(name, selectedGroup)
                }
            ) {
                Text("Добавить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}
