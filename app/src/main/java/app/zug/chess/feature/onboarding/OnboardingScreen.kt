package app.zug.chess.feature.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zug.chess.R
import app.zug.chess.core.data.settings.SettingsRepository
import app.zug.chess.feature.learn.lesson.LessonPhase
import app.zug.chess.feature.learn.lesson.LessonViewModel
import app.zug.chess.feature.learn.lesson.StepContent
import app.zug.chess.ui.components.ZugButton
import app.zug.chess.ui.components.ZugButtonStyle
import app.zug.chess.ui.components.ZugCard
import app.zug.chess.ui.components.ZugChip
import app.zug.chess.ui.components.ZugProgressBar
import app.zug.chess.ui.theme.ZugTheme

/** First-launch flow. [onFinished] opens Today. */
@Composable
fun OnboardingScreen(onFinished: () -> Unit, modifier: Modifier = Modifier, viewModel: OnboardingViewModel = hiltViewModel()) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    Column(modifier = modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        when (ui.step) {
            OnboardingStep.Welcome -> Welcome(ui, viewModel)
            OnboardingStep.Checkin -> Checkin(ui, viewModel)
            OnboardingStep.Coach -> Coach(ui, viewModel)
            OnboardingStep.Goal -> Goal(ui, viewModel, onFinished)
        }
    }
}

@Composable
private fun Page(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.fillMaxSize().padding(ZugTheme.dimens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space16),
    ) { content() }
}

@Composable
private fun ZugTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val colors = ZugTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
        shape = ZugTheme.shapes.button,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = visualTransformation,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = colors.text,
            unfocusedTextColor = colors.text,
            focusedBorderColor = colors.text,
            unfocusedBorderColor = colors.hairline,
            focusedLabelColor = colors.muted,
            unfocusedLabelColor = colors.muted,
            cursorColor = colors.text,
        ),
    )
}

@Composable
private fun Welcome(ui: OnboardingUiState, vm: OnboardingViewModel) {
    Page {
        Spacer(Modifier.weight(1f))
        Image(
            painter = painterResource(R.drawable.ic_wordmark),
            contentDescription = stringResource(R.string.wordmark_description),
            modifier = Modifier.height(ZugTheme.dimens.space32),
        )
        Text(text = stringResource(R.string.onboarding_tagline), style = ZugTheme.typography.title, color = ZugTheme.colors.muted)
        ZugTextField(ui.name, vm::setName, stringResource(R.string.onboarding_name_label))
        Spacer(Modifier.weight(1f))
        ZugButton(text = stringResource(R.string.onboarding_continue), onClick = vm::continueFromWelcome)
    }
}

@Composable
private fun Checkin(ui: OnboardingUiState, vm: OnboardingViewModel) {
    val lesson = ui.checkinLesson ?: return
    val result = ui.checkinResult
    if (result != null) {
        CheckinResults(result, onContinue = vm::continueFromCheckin)
        return
    }
    val lessonVm: LessonViewModel = hiltViewModel(key = "checkin")
    val lessonUi by lessonVm.state.collectAsStateWithLifecycle()
    val haptics by lessonVm.haptics.collectAsStateWithLifecycle()
    LaunchedEffect(lesson) { lessonVm.startCustom(lesson, "") }
    LaunchedEffect(lessonUi.phase) {
        if (lessonUi.phase == LessonPhase.Complete) vm.finishCheckin(lessonUi.scoredIndices, lessonUi.helpedIndices)
    }
    val dimens = ZugTheme.dimens
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = dimens.screenPadding, vertical = dimens.space8),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dimens.space12),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.onboarding_checkin_title), style = ZugTheme.typography.label, color = ZugTheme.colors.text)
                val done = lessonUi.stepIndex + if (lessonUi.stepDone) 1 else 0
                ZugProgressBar(
                    progress = if (lessonUi.stepCount == 0) 0f else done.toFloat() / lessonUi.stepCount,
                    modifier = Modifier.padding(top = dimens.space8),
                )
            }
            ZugChip(text = stringResource(R.string.onboarding_skip), outlined = true, onClick = vm::skipCheckin)
        }
        if (lessonUi.phase == LessonPhase.Playing) StepContent(lessonUi, haptics, lessonVm)
    }
}

@Composable
private fun CheckinResults(result: CheckinResultUi, onContinue: () -> Unit) {
    val dimens = ZugTheme.dimens
    val colors = ZugTheme.colors
    Page {
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ZugCard(modifier = Modifier.fillMaxWidth(), raised = true) {
                Text(text = stringResource(R.string.onboarding_checkin_results), style = ZugTheme.typography.headline, color = colors.text)
                if (result.passed.isEmpty()) {
                    Text(
                        text = stringResource(R.string.onboarding_checkin_none),
                        style = ZugTheme.typography.body,
                        color = colors.muted,
                        modifier = Modifier.padding(top = dimens.space8),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.onboarding_checkin_passed),
                        style = ZugTheme.typography.body,
                        color = colors.muted,
                        modifier = Modifier.padding(top = dimens.space8),
                    )
                    result.passed.forEach {
                        Text(text = "✓ $it", style = ZugTheme.typography.label, color = colors.good, modifier = Modifier.padding(top = dimens.space8))
                    }
                }
                if (result.missed.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.onboarding_checkin_missed, result.missed.joinToString(", ")),
                        style = ZugTheme.typography.body,
                        color = colors.muted,
                        modifier = Modifier.padding(top = dimens.space12),
                    )
                }
            }
        }
        ZugButton(text = stringResource(R.string.onboarding_continue), onClick = onContinue)
    }
}

@Composable
private fun Coach(ui: OnboardingUiState, vm: OnboardingViewModel) {
    var key by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val colors = ZugTheme.colors
    Page {
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space16)) {
            Text(text = stringResource(R.string.onboarding_coach_title), style = ZugTheme.typography.headline, color = colors.text)
            Text(text = stringResource(R.string.onboarding_coach_body), style = ZugTheme.typography.bodyLarge, color = colors.muted)
            Text(text = stringResource(R.string.onboarding_coach_body2), style = ZugTheme.typography.bodyLarge, color = colors.muted)
            ZugTextField(
                value = key,
                onValueChange = { key = it },
                label = stringResource(R.string.onboarding_coach_key_label),
                keyboardType = KeyboardType.Password,
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            )
            ZugChip(
                text = stringResource(if (visible) R.string.onboarding_coach_hide else R.string.onboarding_coach_show),
                outlined = true,
                onClick = { visible = !visible },
            )
        }
        ZugButton(
            text = stringResource(R.string.onboarding_coach_save),
            onClick = { vm.saveKey(key) },
            enabled = key.isNotBlank(),
            loading = ui.savingKey,
        )
        ZugButton(text = stringResource(R.string.onboarding_coach_skip), onClick = vm::skipCoach, style = ZugButtonStyle.Ghost)
    }
}

@Composable
private fun Goal(ui: OnboardingUiState, vm: OnboardingViewModel, onFinished: () -> Unit) {
    val colors = ZugTheme.colors
    Page {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ZugTheme.dimens.space12)) {
            Text(text = stringResource(R.string.onboarding_goal_title), style = ZugTheme.typography.headline, color = colors.text)
            Text(text = stringResource(R.string.onboarding_goal_body), style = ZugTheme.typography.bodyLarge, color = colors.muted)
            GoalOption(
                title = stringResource(R.string.onboarding_goal_full),
                detail = stringResource(R.string.onboarding_goal_full_detail),
                selected = ui.goalMinutes == SettingsRepository.GOAL_FULL_MINUTES,
                onClick = { vm.setGoal(SettingsRepository.GOAL_FULL_MINUTES) },
            )
            GoalOption(
                title = stringResource(R.string.onboarding_goal_quick),
                detail = stringResource(R.string.onboarding_goal_quick_detail),
                selected = ui.goalMinutes == SettingsRepository.GOAL_QUICK_MINUTES,
                onClick = { vm.setGoal(SettingsRepository.GOAL_QUICK_MINUTES) },
            )
        }
        ZugButton(text = stringResource(R.string.onboarding_finish), onClick = { vm.finish(onFinished) })
    }
}

@Composable
private fun GoalOption(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    val colors = ZugTheme.colors
    ZugCard(modifier = Modifier.fillMaxWidth(), onClick = onClick, raised = selected, outlined = true) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = ZugTheme.typography.title, color = colors.text)
                Text(text = detail, style = ZugTheme.typography.body, color = colors.muted)
            }
            if (selected) Text(text = "✓", style = ZugTheme.typography.title, color = colors.good)
        }
    }
}
