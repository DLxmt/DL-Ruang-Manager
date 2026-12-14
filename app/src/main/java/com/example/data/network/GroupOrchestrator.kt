package com.example.data.network

import com.example.data.model.GroupMode

/**
 * Padanan group_orchestrator.rs DL Akun Manager.
 * Satu instruksi grup dipecah menjadi langkah kerja per anggota
 * sesuai mode komunikasi, lalu hasil tiap langkah dikumpulkan
 * kembali ke grup oleh ViewModel.
 */
object GroupOrchestrator {

    enum class StepKind { PARALLEL, DRAFT, REVIEW, RELAY, COMMAND_PLAN, WORKER, COMMAND_SUMMARY }

    data class Step(val memberIndex: Int, val kind: StepKind, val round: Int = 1)

    fun plan(mode: GroupMode, memberCount: Int): List<Step> {
        if (memberCount <= 0) return emptyList()
        return when (mode) {
            GroupMode.PARALLEL ->
                (0 until memberCount).map { Step(it, StepKind.PARALLEL) }
            GroupMode.REVIEW ->
                (0 until memberCount).map {
                    Step(it, if (it == 0) StepKind.DRAFT else StepKind.REVIEW)
                }
            GroupMode.A2A_RELAY ->
                (0 until memberCount).map { Step(it, StepKind.RELAY) }
            GroupMode.COMMANDER ->
                if (memberCount == 1) listOf(Step(0, StepKind.WORKER))
                else listOf(Step(0, StepKind.COMMAND_PLAN)) +
                    (1 until memberCount).map { Step(it, StepKind.WORKER) } +
                    Step(0, StepKind.COMMAND_SUMMARY)
        }
    }
}
