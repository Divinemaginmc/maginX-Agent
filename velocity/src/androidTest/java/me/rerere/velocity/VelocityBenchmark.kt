package me.rerere.velocity

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VelocityBenchmark {
    @get:Rule val benchmark = MacrobenchmarkRule()

    @Test fun coldNoProfile() = startup(StartupMode.COLD, CompilationMode.None())
    @Test fun coldProfiled() = startup(StartupMode.COLD, profiled())
    @Test fun warmProfiled() = startup(StartupMode.WARM, profiled())

    private fun profiled() = CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.Require)

    private fun startup(mode: StartupMode, compilation: CompilationMode) {
        benchmark.measureRepeated(
            packageName = "excp.rikkahub.perf",
            metrics = listOf(StartupTimingMetric(), FrameTimingMetric()),
            compilationMode = compilation,
            startupMode = mode,
            iterations = 10,
            setupBlock = { pressHome() },
        ) {
            startActivityAndWait()
            device.waitForIdle()
        }
    }
}
