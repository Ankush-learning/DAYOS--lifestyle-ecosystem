package com.dayos.app.domain

import com.dayos.app.data.local.DayosDatabase
import com.dayos.app.data.local.UserPreferencesStore
import com.dayos.app.data.local.entity.*
import com.dayos.scheduling.model.BlockStatus
import com.dayos.scheduling.model.ItemKind
import com.dayos.scheduling.model.SchedulingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Idempotent one-time bootstrapper for Ankush's Personal Operating System configuration
 * and confirmed KLE Tech Sem V Div A Lab B1 timetable (valid through 29 Dec 2026).
 *
 * Guarantees:
 * - Never fabricates completion history, streaks, or bank balances.
 * - Uses ASSISTED scheduling mode by default.
 * - Runs once per version flag so user edits are never overwritten.
 */
object AnkushProfileSeeder {

    suspend fun seedIfNeeded(
        db: DayosDatabase,
        prefs: UserPreferencesStore
    ) = withContext(Dispatchers.IO) {
        if (prefs.isProfileSeeded()) return@withContext

        // 1. User preferences: Assisted scheduling, realistic wake/sleep (no forced 5 AM routine)
        prefs.setSchedulingMode(SchedulingMode.ASSISTED)
        prefs.setWakeSleep(wakeMinute = 8 * 60, sleepMinute = 23 * 60 + 30)

        // 2. Active Goals (8 structured goals, 0 fake completed minutes)
        val gInternship = GoalEntity(
            id = "goal_internship",
            name = "Secure a Technical Internship",
            description = "Primary: SDE + Backend. Secondary: Cloud/DevOps + QA. Additional: Data Analytics. Stretch: AI Application Engineering.",
            category = "Career",
            priority = "CRITICAL",
            importanceWeight = 3.0,
            weeklyCommitmentMinutes = 15 * 60,
            completedMinutesTotal = 0,
            completionCriteria = "Resume, LinkedIn, 2-4 flagship projects, consistent DSA & applications."
        )
        val gPortfolio = GoalEntity(
            id = "goal_portfolio",
            name = "Build a Strong Technical Portfolio",
            description = "Curate and polish 2-4 flagship projects from github.com/Ankush-learning with clean READMEs and deployments.",
            category = "Portfolio",
            priority = "HIGH",
            importanceWeight = 2.6,
            weeklyCommitmentMinutes = 5 * 60,
            completedMinutesTotal = 0
        )
        val gDsaCore = GoalEntity(
            id = "goal_dsa_core",
            name = "Develop DSA & Core CS Fundamentals",
            description = "Arrays, strings, trees, graphs, DP + OOP, DBMS/SQL, OS, CN.",
            category = "Technical",
            priority = "HIGH",
            importanceWeight = 2.7,
            weeklyCommitmentMinutes = 8 * 60,
            completedMinutesTotal = 0
        )
        val gCareerPresence = GoalEntity(
            id = "goal_linkedin_resume",
            name = "Establish Professional LinkedIn & Resume",
            description = "One-page ATS resume, LinkedIn profile, GitHub profile README, and verified hackathon register.",
            category = "Career",
            priority = "HIGH",
            importanceWeight = 2.4,
            weeklyCommitmentMinutes = 2 * 60,
            completedMinutesTotal = 0
        )
        val gAcademics = GoalEntity(
            id = "goal_academics",
            name = "Improve Academic Performance (Sem V CSE-AI)",
            description = "KLE Tech Sem V Div A (B1): DL, CNS, PGC, CC, AISD, MP.",
            category = "Academics",
            priority = "HIGH",
            importanceWeight = 2.3,
            weeklyCommitmentMinutes = 4 * 60,
            completedMinutesTotal = 0
        )
        val gFitness = GoalEntity(
            id = "goal_fitness",
            name = "Become Physically Stronger & Fitter",
            description = "Consistent resistance training (4 sessions/wk), cardio endurance, sleep consistency, sustainable nutrition.",
            category = "Fitness",
            priority = "MEDIUM",
            importanceWeight = 1.9,
            weeklyCommitmentMinutes = 4 * 60,
            completedMinutesTotal = 0
        )
        val gCreative = GoalEntity(
            id = "goal_creative",
            name = "Improve Video Editing & Music Production",
            description = "Cinematic/reconstruction edits, original beats, Hindi rap songwriting, consistent Instagram/YouTube output.",
            category = "Creative",
            priority = "MEDIUM",
            importanceWeight = 1.7,
            weeklyCommitmentMinutes = 3 * 60,
            completedMinutesTotal = 0
        )
        val gFinance = GoalEntity(
            id = "goal_finance",
            name = "Build Financial Discipline",
            description = "Track daily expenses, college & food spending, monitor unnecessary purchases, and build savings.",
            category = "Finance",
            priority = "MEDIUM",
            importanceWeight = 1.5,
            weeklyCommitmentMinutes = 60,
            completedMinutesTotal = 0
        )

        listOf(
            gInternship, gPortfolio, gDsaCore, gCareerPresence,
            gAcademics, gFitness, gCreative, gFinance
        ).forEach { db.goalDao().upsert(it) }

        // Weekly goal allocations (exact starting targets from profile)
        listOf(
            GoalAllocationEntity("alloc_dsa", gInternship.id, "DSA", 5 * 60, 60, "HIGH_FOCUS"),
            GoalAllocationEntity("alloc_core_cs", gInternship.id, "Core CS", 3 * 60, 45, "HIGH_FOCUS"),
            GoalAllocationEntity("alloc_dev", gInternship.id, "Development & Projects", 5 * 60, 60, "HIGH_FOCUS"),
            GoalAllocationEntity("alloc_apps", gInternship.id, "Internship Prep & Applications", 2 * 60, 45, "MODERATE"),
            GoalAllocationEntity("alloc_acad", gAcademics.id, "Sem V Revision", 4 * 60, 45, "MODERATE"),
            GoalAllocationEntity("alloc_fit", gFitness.id, "Strength & Cardio", 4 * 60, 60, "PHYSICAL"),
            GoalAllocationEntity("alloc_creative", gCreative.id, "Editing & Music", 3 * 60, 60, "LOW_ENERGY")
        ).forEach { db.goalDao().upsertAllocation(it) }

        // 3. Suggested Daily/Weekly Habits (10 adjustable targets, 0 fake logs)
        listOf(
            HabitEntity("hab_dsa", "DSA practice", "Problem solving & patterns", "Technical", 5, "MON,TUE,WED,THU,FRI", 60, goalId = gDsaCore.id),
            HabitEntity("hab_tech", "Technical learning", "Backend, Cloud/DevOps, QA, AI", "Technical", 5, "MON,TUE,WED,THU,FRI", 45, goalId = gInternship.id),
            HabitEntity("hab_proj", "Project development", "Flagship GitHub projects", "Portfolio", 4, "TUE,WED,THU,SAT", 60, goalId = gPortfolio.id),
            HabitEntity("hab_acad", "College revision", "DL, CNS, PGC, CC, AISD", "Academics", 5, "MON,TUE,WED,THU,FRI", 45, goalId = gAcademics.id),
            HabitEntity("hab_ex", "Exercise", "Strength training / cardio", "Fitness", 4, "MON,TUE,THU,SAT", 45, goalId = gFitness.id),
            HabitEntity("hab_read", "Reading / independent learning", "Tech blogs, books, papers", "Personal", 3, "WED,FRI,SUN", 30),
            HabitEntity("hab_creative", "Creative work", "Video editing / music / Hindi rap", "Creative", 3, "FRI,SAT,SUN", 45, goalId = gCreative.id),
            HabitEntity("hab_journal", "Daily journaling", "Reflection & daily review", "Personal", 7, "MON,TUE,WED,THU,FRI,SAT,SUN", 10),
            HabitEntity("hab_expense", "Daily expense tracking", "Log transactions in Finance", "Finance", 7, "MON,TUE,WED,THU,FRI,SAT,SUN", 5, goalId = gFinance.id),
            HabitEntity("hab_sleep", "Consistent sleep routine", "Wind-down & sleep hygiene", "Fitness", 7, "MON,TUE,WED,THU,FRI,SAT,SUN", 15, goalId = gFitness.id)
        ).forEach { db.habitDao().upsertHabit(it) }

        // 4. Manageable Starter Tasks (connected to goals, 0 fake completions)
        val today = LocalDate.now()
        val todayIso = today.toString()
        val weekIso = today.plusDays(4).toString()

        listOf(
            // Career one-time tasks
            TaskEntity("tsk_linkedin", "Create & structure LinkedIn profile", "Add KLE Tech CSE-AI, projects, and hackathon achievements", "DEADLINE_DRIVEN", "CRITICAL", 45, dueDateIso = todayIso, category = "Career", goalId = gCareerPresence.id),
            TaskEntity("tsk_resume", "Prepare one-page ATS resume", "Highlight SDE/Backend skills, flagship projects, and hackathons", "DEADLINE_DRIVEN", "CRITICAL", 60, dueDateIso = weekIso, category = "Career", goalId = gCareerPresence.id),
            TaskEntity("tsk_gh_readme", "Update GitHub profile README (Ankush-learning)", "Showcase top 2-4 flagship projects cleanly", "FLEXIBLE_TASK", "HIGH", 45, dueDateIso = weekIso, category = "Portfolio", goalId = gPortfolio.id),
            TaskEntity("tsk_flagship", "Audit GitHub repos & pick 2-4 flagship projects", "Evaluate GeoPilot, IERS, Smart Garbage, Fake Review Detection, Disaster Response", "FLEXIBLE_TASK", "HIGH", 45, dueDateIso = todayIso, category = "Portfolio", goalId = gPortfolio.id),
            TaskEntity("tsk_hackathons", "Document hackathon achievements (verify dates)", "SIH participation, IIM finalist, Inter-dept winner", "FLEXIBLE_TASK", "MEDIUM", 30, category = "Career", goalId = gCareerPresence.id),
            TaskEntity("tsk_intern_research", "Research SDE & Backend internship openings", "Shortlist 10 target roles and deadlines", "FLEXIBLE_TASK", "HIGH", 45, dueDateIso = weekIso, category = "Career", goalId = gInternship.id),

            // Recurring / Core Technical & Academic
            TaskEntity("tsk_dsa_session", "DSA practice — Arrays, Strings & Hashing", "Solve 2-3 focused problems with complexity notes", "FLEXIBLE_TASK", "CRITICAL", 60, dueDateIso = todayIso, recurrenceRule = "WEEKDAYS", category = "DSA", goalId = gDsaCore.id, energyPreference = "HIGH_FOCUS"),
            TaskEntity("tsk_core_cs", "Core CS revision — DBMS & SQL / OS / CN", "30-minute focused concept review", "FLEXIBLE_TASK", "HIGH", 30, dueDateIso = todayIso, recurrenceRule = "WEEKDAYS", category = "Core CS", goalId = gDsaCore.id, energyPreference = "HIGH_FOCUS"),
            TaskEntity("tsk_backend_dev", "Backend / Project development session", "Advance flagship project or REST API + PostgreSQL", "FLEXIBLE_TASK", "HIGH", 60, dueDateIso = todayIso, recurrenceRule = "WEEKDAYS", category = "Development", goalId = gPortfolio.id, energyPreference = "HIGH_FOCUS"),
            TaskEntity("tsk_sem5_rev", "Sem V revision (DL / CNS / PGC / CC / AISD)", "Review today's lecture notes and pending assignments", "FLEXIBLE_TASK", "HIGH", 45, dueDateIso = todayIso, recurrenceRule = "WEEKDAYS", category = "Academics", goalId = gAcademics.id)
        ).forEach { db.taskDao().upsert(it) }

        // 5. Knowledge Vault Structure (Editable Markdown notes across requested folders)
        listOf(
            NoteEntity(
                id = "note_profile_roadmap",
                title = "Internship Roadmap & Target Roles",
                folder = "Career & Internship",
                tagsCsv = "career,internship,roadmap",
                linkedGoalId = gInternship.id,
                contentMarkdown = """
                    # Internship Readiness — Ankush
                    **Guiding Principle:** LEARN. BUILD. CREATE. IMPROVE.

                    ## Target Roles (Priority Order)
                    1. **Primary:** Software Developer / SDE Intern, Backend / Full-stack Developer Intern
                    2. **Secondary:** Cloud / DevOps Trainee, QA / Test Automation Intern
                    3. **Additional:** Data Analyst Intern
                    4. **Stretch:** AI Application Engineering Intern

                    ## Linked Notes
                    - [[Achievements Register]]
                    - [[Portfolio Audit — Ankush-learning]]
                    - [[DSA Curriculum Tracker]]
                    - [[Core CS Index]]
                """.trimIndent()
            ),
            NoteEntity(
                id = "note_achievements",
                title = "Achievements Register",
                folder = "Career & Internship",
                tagsCsv = "hackathons,certificates,resume",
                linkedGoalId = gCareerPresence.id,
                contentMarkdown = """
                    # Hackathon & Technical Achievements
                    > Exact official event names, dates, and organisers are kept editable pending verification.

                    - **Smart India Hackathon (SIH)** — Participation certificate *(Date/Edition: pending verification)*
                    - **IIM Hackathon** — Finalist certificate *(Event name & date: pending verification)*
                    - **Inter-department Hackathon** — Winner certificate *(Smart Garbage Collection Management System — date pending verification)*
                """.trimIndent()
            ),
            NoteEntity(
                id = "note_portfolio_audit",
                title = "Portfolio Audit — Ankush-learning",
                folder = "Projects",
                tagsCsv = "github,portfolio,projects",
                linkedGoalId = gPortfolio.id,
                contentMarkdown = """
                    # Project Curation — github.com/Ankush-learning
                    **Objective:** Polish 2–4 genuinely impressive flagship projects; archive or document the rest honestly.

                    - **Smart Garbage Collection Management System** — Hackathon-winning project *(Status: Review for polish)*
                    - **GeoPilot** — Intelligent GIS analysis platform (PostGIS, spatial analysis) *(Status: Flagship candidate)*
                    - **IERS (Intelligent Emergency Response System)** — PostGIS, pgRouting, emergency routing *(Status: Flagship candidate)*
                    - **Fake / Low-Quality Review Detection** — NLP & ML *(Status: Review for polish)*
                    - **Disaster Response Platform** — Web + database + mapping *(Status: Review)*
                    - **Parallel Computing & GPU-Aware Memory Management** — Systems experiments *(Status: Document benchmarks)*
                """.trimIndent()
            ),
            NoteEntity(
                id = "note_dsa",
                title = "DSA Curriculum Tracker",
                folder = "DSA & Algorithms",
                tagsCsv = "dsa,algorithms,sde",
                linkedGoalId = gDsaCore.id,
                contentMarkdown = """
                    # DSA Progression
                    - [ ] Arrays & Strings
                    - [ ] Hashing
                    - [ ] Searching, Sorting & Binary Search
                    - [ ] Two Pointers & Sliding Window
                    - [ ] Linked Lists, Stacks & Queues
                    - [ ] Trees & Graphs
                    - [ ] Dynamic Programming
                    - [ ] Time & Space Complexity Mastery
                """.trimIndent()
            ),
            NoteEntity(
                id = "note_core_cs",
                title = "Core CS Index",
                folder = "Core Computer Science",
                tagsCsv = "oop,dbms,os,cn",
                linkedGoalId = gDsaCore.id,
                contentMarkdown = """
                    # Core Computer Science
                    - **OOP:** Encapsulation, Polymorphism, Design Patterns
                    - **DBMS & SQL:** Normalization, Indexing, Transactions, Joins
                    - **Operating Systems:** Processes, Threads, Scheduling, Deadlocks, Virtual Memory
                    - **Computer Networks:** OSI/TCP-IP, HTTP/HTTPS, DNS, Routing
                """.trimIndent()
            ),
            NoteEntity(
                id = "note_backend",
                title = "Backend, Cloud, QA & AI Stack",
                folder = "Backend & Full-stack Development",
                tagsCsv = "backend,devops,qa,ai",
                contentMarkdown = """
                    # Engineering Tracks
                    - **Backend & Full-stack:** Node.js, Express, Spring Boot, REST APIs, Auth, PostgreSQL, MySQL, MongoDB, React, Next.js, TypeScript
                    - **Cloud & DevOps:** Linux, Docker, CI/CD, AWS, Kubernetes fundamentals
                    - **QA Automation:** Test cases, Postman, Playwright, Selenium
                    - **Data & AI:** Python, Pandas, NumPy, Power BI, ML fundamentals, LLM APIs, Embeddings, RAG
                """.trimIndent()
            ),
            NoteEntity(
                id = "note_timetable",
                title = "Sem V CSE-AI (Div A · B1) Timetable",
                folder = "College & Academics",
                tagsCsv = "kle-tech,sem5,b1,timetable",
                linkedGoalId = gAcademics.id,
                contentMarkdown = """
                    # KLE Technological University — Sem V CSE (AI) · Div A · Lab B1
                    *Valid through 29 December 2026.*

                    - **Mon:** 09:00 DL · 10:15 CNS · 11:15 DL · 13:30–16:30 DL LAB (B1)
                    - **Tue:** 09:00–11:15 PGC LAB (B1) · 11:15 CC · 13:30 PGC · 14:30 AISD
                    - **Wed:** 09:00 PGC · 10:15 DL · 11:15 CNS · 13:30–16:15 MP
                    - **Thu:** 09:00–11:00 CC LAB (B1) · 11:15 CC · 13:30–16:15 AISD
                    - **Fri:** 09:00–11:15 PGC LAB (B1) · 11:15 DL · 13:30 CNS
                    - **Sat:** 09:00 PGC · 10:15 CC
                    - **Sun:** No college classes
                """.trimIndent()
            ),
            NoteEntity(
                id = "note_creative",
                title = "Video Editing & Music Production Hub",
                folder = "Creative Work",
                tagsCsv = "video-editing,music,hindi-rap,youtube,instagram",
                linkedGoalId = gCreative.id,
                contentMarkdown = """
                    # Creative Ambitions
                    - **Video Editing:** Storytelling, cinematic edits, reconstruction edits, short-form reels/shorts.
                    - **Music Production:** Original beats, sound design, Hindi rap songwriting, finishing & releasing tracks.
                    - **Content Creation:** Consistent Instagram & YouTube cadence.
                """.trimIndent()
            ),
            NoteEntity(
                id = "note_daily_init",
                title = todayIso,
                folder = "Daily Journal",
                tagsCsv = "daily,journal",
                isDailyNote = true,
                contentMarkdown = "# $todayIso\n\n## Top 3 Priorities\n- \n\n## Learning & Progress\n- \n\n## Creative / Personal\n- "
            )
        ).forEach { db.knowledgeDao().upsertNote(it) }

        // 6. Smart File Organizer Rules (WhatsApp academic groups + Sem V subjects, COPY-only)
        listOf(
            FileRuleEntity("rule_wa_acad", "WhatsApp Academic Groups", "whatsapp,notes,unit,module,lecture,syllabus", "pdf,pptx,ppt,docx,doc", "Academics/Inbox", true, true),
            FileRuleEntity("rule_sem5_dl", "Deep Learning (DL)", "deep learning,dl ,cnn,rnn,backprop,transformer,neural", "pdf,pptx,docx,ipynb", "Academics/Machine Learning", true, true),
            FileRuleEntity("rule_sem5_cns", "Computer Networks & Security (CNS)", "cns,network,cryptography,tcp,udp,routing,security", "pdf,pptx,docx", "Academics/Computer Networks", true, true),
            FileRuleEntity("rule_sem5_cc", "Cloud Computing (CC)", "cloud,docker,kubernetes,aws,virtualization,cc ", "pdf,pptx,docx", "Academics/Cloud Computing", true, true),
            FileRuleEntity("rule_sem5_pgc", "PGC / Parallel Computing", "pgc,cuda,gpu,parallel,openmp,mpi", "pdf,pptx,docx,zip", "Academics/PGC", true, true),
            FileRuleEntity("rule_sem5_aisd", "AISD", "aisd,srs,software design,uml,architecture", "pdf,pptx,docx", "Academics/AISD", true, true),
            FileRuleEntity("rule_career_prep", "Internship & Placement Prep", "internship,resume,interview,placement,dsa,leetcode", "pdf,docx,pptx", "Career/Interview Preparation", true, true)
        ).forEach { db.fileOrganizerDao().upsertRule(it) }

        // 7. Generate initial realistic weekly schedule (Mon..Sun of current week) with protected B1 timetable
        //    and ~3h split personal development blocks inside Ankush's preferred windows!
        val monday = today.with(DayOfWeek.MONDAY)
        for (offset in 0L..6L) {
            val d = monday.plusDays(offset)
            val dateStr = d.toString()
            if (db.scheduleDao().getBlocksForDate(dateStr).isNotEmpty()) continue

            val blocks = mutableListOf<ScheduleBlockEntity>()

            // Protected B1 college classes, commute, and lunch break
            B1TimetableProvider.getProtectedSlots(d).forEach { slot ->
                blocks.add(
                    ScheduleBlockEntity(
                        id = "${slot.id}_$dateStr",
                        dateIso = dateStr,
                        title = slot.title,
                        kind = ItemKind.FIXED_COMMITMENT.name,
                        startMinute = slot.startMinute,
                        endMinute = slot.endMinute,
                        isDayosManaged = true,
                        isLocked = true,
                        status = BlockStatus.PLANNED.name,
                        category = slot.category,
                        priorityScore = 1000.0
                    )
                )
            }

            // Realistic split personal development blocks inside preferred window (~2.5-3h, with 15m breaks)
            val devBlocks = buildInitialDevBlocksForDay(d, dateStr, gInternship.id, gPortfolio.id, gAcademics.id, gFitness.id, gCreative.id)
            blocks.addAll(devBlocks)

            db.scheduleDao().upsertBlocks(blocks)
        }

        prefs.markProfileSeeded()
    }

    private fun buildInitialDevBlocksForDay(
        date: LocalDate,
        dateStr: String,
        gInternshipId: String,
        gPortfolioId: String,
        gAcademicsId: String,
        gFitnessId: String,
        gCreativeId: String
    ): List<ScheduleBlockEntity> {
        fun blk(id: String, title: String, start: Int, dur: Int, cat: String, goalId: String?, kind: ItemKind = ItemKind.FLEXIBLE_TASK) =
            ScheduleBlockEntity(
                id = "${id}_$dateStr",
                dateIso = dateStr,
                title = title,
                kind = kind.name,
                startMinute = start,
                endMinute = start + dur,
                goalId = goalId,
                isDayosManaged = true,
                isLocked = false,
                status = BlockStatus.PLANNED.name,
                category = cat,
                priorityScore = 80.0
            )

        return when (date.dayOfWeek) {
            // Mon preferred: 17:00-20:00 (DSA, Core CS, Fitness)
            DayOfWeek.MONDAY -> listOf(
                blk("dev_mon_1", "DSA Practice", 17 * 60, 60, "DSA", gInternshipId),
                blk("dev_mon_2", "Core CS Revision", 18 * 60 + 15, 45, "Core CS", gInternshipId),
                blk("dev_mon_3", "Strength Workout", 19 * 60 + 15, 45, "Fitness", gFitnessId, ItemKind.RECURRING_HABIT)
            )
            // Tue preferred: 16:00-19:00 (DSA, Backend Dev, Fitness)
            DayOfWeek.TUESDAY -> listOf(
                blk("dev_tue_1", "DSA Practice", 16 * 60, 60, "DSA", gInternshipId),
                blk("dev_tue_2", "Backend Development", 17 * 60 + 15, 60, "Development", gPortfolioId),
                blk("dev_tue_3", "Fitness Session", 18 * 60 + 30, 45, "Fitness", gFitnessId, ItemKind.RECURRING_HABIT)
            )
            // Wed preferred: 16:45-19:45 (DSA, Project Dev, Academics)
            DayOfWeek.WEDNESDAY -> listOf(
                blk("dev_wed_1", "DSA Practice", 16 * 60 + 45, 60, "DSA", gInternshipId),
                blk("dev_wed_2", "Flagship Project Development", 18 * 60, 60, "Portfolio", gPortfolioId),
                blk("dev_wed_3", "Sem V Academic Revision", 19 * 60 + 15, 45, "Academics", gAcademicsId)
            )
            // Thu preferred: 16:45-19:45 (Backend Dev, Core CS, Career Admin)
            DayOfWeek.THURSDAY -> listOf(
                blk("dev_thu_1", "Backend Development", 16 * 60 + 45, 60, "Development", gPortfolioId),
                blk("dev_thu_2", "Core CS Revision", 18 * 60, 45, "Core CS", gInternshipId),
                blk("dev_thu_3", "Career Admin (Resume / LinkedIn)", 19 * 60, 45, "Career", gInternshipId)
            )
            // Fri preferred: 15:00-18:00 (DSA, Revision, Creative Work)
            DayOfWeek.FRIDAY -> listOf(
                blk("dev_fri_1", "DSA Practice", 15 * 60, 60, "DSA", gInternshipId),
                blk("dev_fri_2", "Sem V Revision", 16 * 60 + 15, 45, "Academics", gAcademicsId),
                blk("dev_fri_3", "Creative Session (Music / Editing)", 17 * 60 + 15, 60, "Creative", gCreativeId)
            )
            // Sat preferred: 12:00-15:00 (Project Dev, Internship Applications, Fitness)
            DayOfWeek.SATURDAY -> listOf(
                blk("dev_sat_1", "Project Development", 12 * 60, 60, "Portfolio", gPortfolioId),
                blk("dev_sat_2", "Internship Applications & Prep", 13 * 60 + 15, 45, "Career", gInternshipId),
                blk("dev_sat_3", "Strength & Cardio Workout", 14 * 60 + 15, 45, "Fitness", gFitnessId, ItemKind.RECURRING_HABIT)
            )
            // Sun: Flexible (Weekly review, revision, recovery & planning)
            DayOfWeek.SUNDAY -> listOf(
                blk("dev_sun_1", "Weekly Review & Planning", 10 * 60 + 30, 45, "Planning", gInternshipId),
                blk("dev_sun_2", "Sem V & Core CS Revision", 11 * 60 + 30, 45, "Academics", gAcademicsId),
                blk("dev_sun_3", "Creative Exploration (Music / Editing)", 16 * 60, 60, "Creative", gCreativeId)
            )
        }
    }
}
