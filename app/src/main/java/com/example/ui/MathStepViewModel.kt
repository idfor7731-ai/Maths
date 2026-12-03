package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.MathAiRepository
import com.example.data.local.MathHistoryRepository
import com.example.data.local.MathStepDatabase
import com.example.model.DoubtMessage
import com.example.model.ExplanationLanguage
import com.example.model.LearningMode
import com.example.model.MathSolution
import com.example.util.ImageUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "MathStepViewModel"

sealed interface SolverUiState {
    data object Idle : SolverUiState
    data object Loading : SolverUiState
    data class Success(val solution: MathSolution) : SolverUiState
    data class Error(val message: String) : SolverUiState
}

enum class HistoryFilter { ALL, BOOKMARKED }

data class MainUiState(
    val problemText: String = "",
    val attachedImage: Bitmap? = null,
    val selectedLanguage: ExplanationLanguage = ExplanationLanguage.HINGLISH,
    val learningMode: LearningMode = LearningMode.FULL_STEPS,
    val revealedStepCount: Int = Int.MAX_VALUE,
    val solverState: SolverUiState = SolverUiState.Idle,
    val doubtMessages: List<DoubtMessage> = emptyList(),
    val doubtStreamingText: String? = null,
    val isDoubtLoading: Boolean = false,
    val doubtError: String? = null,
    val doubtInput: String = "",
    val historySearchQuery: String = "",
    val historyFilter: HistoryFilter = HistoryFilter.ALL
)

class MathStepViewModel(application: Application) : AndroidViewModel(application) {

    private val aiRepository = MathAiRepository()
    private val historyRepository = MathHistoryRepository(
        MathStepDatabase.getInstance(application).solvedMathDao()
    )

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    private val _historyFilter = MutableStateFlow(HistoryFilter.ALL)

    val historyItems: StateFlow<List<MathSolution>> = combine(
        historyRepository.allSolved,
        _searchQuery,
        _historyFilter
    ) { items, query, filter ->
        items.filter { item ->
            val matchesFilter = filter == HistoryFilter.ALL || item.isBookmarked
            val q = query.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                item.problemRestated.lowercase().contains(q) ||
                item.topic.lowercase().contains(q) ||
                item.finalAnswer.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun onProblemTextChanged(text: String) {
        _uiState.update { it.copy(problemText = text) }
    }

    fun insertMathSymbol(symbol: String) {
        _uiState.update { state ->
            val current = state.problemText
            val needsSpace = symbol in listOf("=", "+", "-") &&
                current.isNotEmpty() &&
                !current.endsWith(" ")
            val addition = if (needsSpace) " $symbol " else symbol
            state.copy(problemText = current + addition)
        }
    }

    fun selectSampleSum(sum: String) {
        _uiState.update {
            it.copy(
                problemText = sum,
                attachedImage = null
            )
        }
    }

    fun clearInput() {
        _uiState.update {
            it.copy(
                problemText = "",
                attachedImage = null,
                solverState = SolverUiState.Idle,
                doubtMessages = emptyList(),
                doubtStreamingText = null,
                doubtError = null,
                doubtInput = ""
            )
        }
    }

    fun onLanguageSelected(language: ExplanationLanguage) {
        _uiState.update { it.copy(selectedLanguage = language) }
    }

    fun onLearningModeSelected(mode: LearningMode) {
        _uiState.update { state ->
            val newCount = when (mode) {
                LearningMode.FULL_STEPS -> Int.MAX_VALUE
                LearningMode.HINT_FIRST -> 1
            }
            state.copy(
                learningMode = mode,
                revealedStepCount = newCount
            )
        }
    }

    fun revealNextStep() {
        _uiState.update { state ->
            val totalSteps = (state.solverState as? SolverUiState.Success)?.solution?.steps?.size ?: return@update state
            val next = (state.revealedStepCount + 1).coerceAtMost(totalSteps)
            state.copy(revealedStepCount = next)
        }
    }

    fun showAllSteps() {
        _uiState.update { it.copy(revealedStepCount = Int.MAX_VALUE) }
    }

    fun onImageSelected(uri: Uri) {
        viewModelScope.launch {
            val bitmap = ImageUtils.loadDownscaledBitmap(getApplication(), uri)
            if (bitmap != null) {
                _uiState.update { it.copy(attachedImage = bitmap) }
            }
        }
    }

    fun removeAttachedImage() {
        _uiState.update { it.copy(attachedImage = null) }
    }

    fun solveProblem() {
        val current = _uiState.value
        val text = current.problemText.trim()
        val image = current.attachedImage
        if (text.isEmpty() && image == null) {
            _uiState.update {
                it.copy(solverState = SolverUiState.Error("Please type a math sum or attach a photo first."))
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    solverState = SolverUiState.Loading,
                    doubtMessages = emptyList(),
                    doubtStreamingText = null,
                    doubtError = null,
                    doubtInput = ""
                )
            }
            try {
                val solved = aiRepository.solveMathProblem(
                    problemText = text,
                    problemImage = image,
                    language = current.selectedLanguage
                )
                val insertedId = historyRepository.saveSolution(solved)
                val savedSolution = solved.copy(id = insertedId)
                val initialRevealed = if (_uiState.value.learningMode == LearningMode.HINT_FIRST) 1 else Int.MAX_VALUE

                _uiState.update {
                    it.copy(
                        solverState = SolverUiState.Success(savedSolution),
                        revealedStepCount = initialRevealed
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Math solving timed out", e)
                _uiState.update {
                    it.copy(solverState = SolverUiState.Error("Solving took too long. Please check your connection and try again."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to solve math problem", e)
                _uiState.update {
                    it.copy(
                        solverState = SolverUiState.Error(
                            e.localizedMessage ?: "Unable to solve this sum right now. Please try again."
                        )
                    )
                }
            }
        }
    }

    fun onDoubtInputChanged(text: String) {
        _uiState.update { it.copy(doubtInput = text) }
    }

    fun sendDoubt(presetQuestion: String? = null) {
        val state = _uiState.value
        val activeSolution = (state.solverState as? SolverUiState.Success)?.solution ?: return
        val question = (presetQuestion ?: state.doubtInput).trim()
        if (question.isEmpty() || state.isDoubtLoading) return

        val userMsg = DoubtMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = question
        )
        val historyBefore = state.doubtMessages

        _uiState.update {
            it.copy(
                doubtMessages = it.doubtMessages + userMsg,
                doubtInput = if (presetQuestion == null) "" else it.doubtInput,
                isDoubtLoading = true,
                doubtStreamingText = "",
                doubtError = null
            )
        }

        viewModelScope.launch {
            try {
                val reply = aiRepository.askFollowUpDoubt(
                    solution = activeSolution,
                    previousMessages = historyBefore,
                    question = question,
                    language = state.selectedLanguage,
                    onStreamChunk = { partial ->
                        _uiState.update { it.copy(doubtStreamingText = partial) }
                    }
                )
                if (reply.isNotBlank()) {
                    val modelMsg = DoubtMessage(
                        id = UUID.randomUUID().toString(),
                        isUser = false,
                        text = reply
                    )
                    _uiState.update {
                        it.copy(
                            doubtMessages = it.doubtMessages + modelMsg,
                            doubtStreamingText = null,
                            isDoubtLoading = false
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            doubtStreamingText = null,
                            isDoubtLoading = false,
                            doubtError = "No answer received. Please try again."
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Follow-up doubt timed out", e)
                _uiState.update {
                    it.copy(
                        doubtStreamingText = null,
                        isDoubtLoading = false,
                        doubtError = "Request timed out. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Follow-up doubt failed", e)
                _uiState.update {
                    it.copy(
                        doubtStreamingText = null,
                        isDoubtLoading = false,
                        doubtError = e.localizedMessage ?: "Failed to answer doubt."
                    )
                }
            }
        }
    }

    fun toggleCurrentBookmark() {
        val current = (_uiState.value.solverState as? SolverUiState.Success)?.solution ?: return
        val newBookmarked = !current.isBookmarked
        viewModelScope.launch {
            if (current.id > 0L) {
                historyRepository.toggleBookmark(current.id, newBookmarked)
            }
            _uiState.update { state ->
                val active = (state.solverState as? SolverUiState.Success)?.solution ?: return@update state
                state.copy(solverState = SolverUiState.Success(active.copy(isBookmarked = newBookmarked)))
            }
        }
    }

    fun toggleHistoryBookmark(solution: MathSolution) {
        viewModelScope.launch {
            historyRepository.toggleBookmark(solution.id, !solution.isBookmarked)
            val current = (_uiState.value.solverState as? SolverUiState.Success)?.solution
            if (current != null && current.id == solution.id) {
                _uiState.update {
                    it.copy(solverState = SolverUiState.Success(current.copy(isBookmarked = !solution.isBookmarked)))
                }
            }
        }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch {
            historyRepository.deleteSolution(id)
        }
    }

    fun openFromHistory(solution: MathSolution) {
        _uiState.update {
            it.copy(
                problemText = solution.problemRestated,
                attachedImage = null,
                solverState = SolverUiState.Success(solution),
                learningMode = LearningMode.FULL_STEPS,
                revealedStepCount = Int.MAX_VALUE,
                doubtMessages = emptyList(),
                doubtStreamingText = null,
                doubtError = null
            )
        }
    }

    fun onHistorySearchChanged(query: String) {
        _searchQuery.value = query
        _uiState.update { it.copy(historySearchQuery = query) }
    }

    fun onHistoryFilterChanged(filter: HistoryFilter) {
        _historyFilter.value = filter
        _uiState.update { it.copy(historyFilter = filter) }
    }
}
