package com.example.data.local

import com.example.model.MathSolution
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class MathHistoryRepository(private val dao: SolvedMathDao) {
    val allSolved: Flow<List<MathSolution>> = dao.getAllSolved().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun saveSolution(solution: MathSolution): Long {
        return dao.insertSolved(solution.toEntity())
    }

    suspend fun toggleBookmark(id: Long, bookmarked: Boolean) {
        dao.setBookmarked(id, bookmarked)
    }

    suspend fun deleteSolution(id: Long) {
        dao.deleteById(id)
    }
}
