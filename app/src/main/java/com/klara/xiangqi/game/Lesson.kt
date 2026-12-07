package com.klara.xiangqi.game

/**
 * 教学课程的走法目标：
 * - EXACT：照谱走（着法写成明确的一步，一般只有一个）
 * - SAVE：把被对方盯着的子挪到安全处（落点不限，只要走过去之后不在对方火力下）
 */
enum class LessonGoal { EXACT, SAVE }

/**
 * 一课里的一步。玩家走对之后，电脑按 [reply] 应一手（0 = 不该应手），
 * 然后讲评 [tip]；走错就退回去，提示 [wrong]。
 */
class LessonStep(
    val goal: LessonGoal,
    /** EXACT 用：允许的着法（MoveGen 编码） */
    val moves: IntArray = IntArray(0),
    /** SAVE 用：必须挪走的那个子 */
    val saveSq: Int = -1,
    /** 电脑的应手（0 = 无） */
    val reply: Int = 0,
    /** 走对之后的讲评 */
    val tip: String,
    /** 走错时的提醒 */
    val wrong: String
)

/** 一课：开局局面 + 若干步 + 结束语 */
class Lesson(
    val title: String,
    val subtitle: String,
    /** 开局前的一句话，进课后也显示在提示区 */
    val intro: String,
    val cells: IntArray,
    val steps: List<LessonStep>,
    val outro: String
) {

    /**
     * 玩家的这步算不算这一步要的：
     * - EXACT：和答案逐个比对
     * - SAVE：必须挪的是被盯上的那个子，且落点不在对方的火力下
     */
    fun accepts(step: LessonStep, board: Board, from: Int, to: Int): Boolean {
        if (step.goal == LessonGoal.EXACT) {
            return step.moves.any {
                MoveGen.fromOf(it) == from && MoveGen.toOf(it) == to
            }
        }
        if (from != step.saveSq) return false
        val move = MoveGen.makeMove(from, to)
        if (!MoveGen.isLegal(board, move, board.sideToMove)) return false
        val captured = board.make(move)
        // make 之后轮到对方走，正好用对方查这个落点挨不挨打
        val safe = !MoveGen.isAttacked(board, to, board.sideToMove)
        board.unmake(move, captured)
        return safe
    }
}

private fun mv(fr: Int, fc: Int, tr: Int, tc: Int): Int =
    MoveGen.makeMove(squareOf(fr, fc), squareOf(tr, tc))

private class Pos {
    val cells = IntArray(BOARD_SIZE)
    fun red(r: Int, c: Int, kind: Int) {
        cells[squareOf(r, c)] = pieceOf(Side.RED, kind)
    }

    fun black(r: Int, c: Int, kind: Int) {
        cells[squareOf(r, c)] = pieceOf(Side.BLACK, kind)
    }
}

private fun pos(block: Pos.() -> Unit): IntArray = Pos().apply(block).cells

/**
 * 五课入门：只挑「跟电脑下最容易吃亏」的几件事——
 * 开局先出大子、看住自己的大子、认两个最简单的杀、白送的子要吃掉。
 * 局面都是手摆的，[KnowledgeCheck]（dev 脚本）会逐课重放，确认着法合法、最后一步真的是将死。
 */
object Lessons {

    val all: List<Lesson> = listOf(opening(), guard(), mateHorse(), mateRook(), freePiece())

    /** 第 1 课：中炮开局三步，跟着走一遍就知道开局该动谁 */
    private fun opening() = Lesson(
        title = "开局先出大子",
        subtitle = "炮、马、车各动一步",
        intro = "开局就一件事：把车马炮摆出来。跟着走三步。",
        cells = IntArray(BOARD_SIZE), // 标准开局 = 全 0，由 Game 按开局摆子
        steps = listOf(
            LessonStep(
                goal = LessonGoal.EXACT,
                moves = intArrayOf(mv(7, 7, 7, 4)),
                reply = mv(0, 1, 2, 2),
                tip = "中炮占住中路，正对着对方的中卒，这是最直接的进攻起手。",
                wrong = "这一课先练中炮：把右边的炮平到中间那条线上（炮二平五）。"
            ),
            LessonStep(
                goal = LessonGoal.EXACT,
                moves = intArrayOf(mv(9, 7, 7, 6)),
                reply = mv(0, 0, 0, 1),
                tip = "马跳到炮旁边：护住中炮，也给自己留了过河的路。",
                wrong = "先把右马跳出来（马二进三）。大子动得越多，后面越好下。"
            ),
            LessonStep(
                goal = LessonGoal.EXACT,
                moves = intArrayOf(mv(9, 8, 9, 7)),
                tip = "三个大子都出来了。开局别急着拱兵，兵冲早了反给别人当靶子。",
                wrong = "把右边的车拉到空出来的这条线上（车一平二）。车要站在没兵挡的路上。"
            )
        ),
        outro = "开局的顺序：先出车马炮，一个子别连走两三次，兵最后再动。"
    )

    /** 第 2 课：马踩住车，练「先看自己的子有没有被盯着」 */
    private fun guard() = Lesson(
        title = "看住自己的车",
        subtitle = "被马踩住先挪开",
        intro = "黑马正踩在你的车上，下一步就能白吃。车是最大的子，先把它挪到安全的地方。",
        cells = pos {
            red(9, 3, Kind.KING)
            red(5, 6, Kind.ROOK)
            black(0, 4, Kind.KING)
            black(0, 3, Kind.ADVISOR)
            black(0, 5, Kind.ADVISOR)
            black(3, 5, Kind.HORSE)
        },
        steps = listOf(
            LessonStep(
                goal = LessonGoal.SAVE,
                saveSq = squareOf(5, 6),
                reply = mv(0, 3, 1, 4),
                tip = "对，先挪开。被马、炮盯着的时候，别急着对攻，先把子救出来。",
                wrong = "黑马正踩着你的车，再不走就白丢。先点你的车，把它挪到黑马踩不到的地方。"
            )
        ),
        outro = "轮到自己走，先扫一眼：自己的车、马、炮，有没有被对方瞄着。"
    )

    /** 第 3 课：马后炮，一步将死 */
    private fun mateHorse() = Lesson(
        title = "马后炮 · 一步杀",
        subtitle = "炮借马当炮架",
        intro = "对方的将孤零零在底线。找一步能直接把它将死的棋。",
        cells = pos {
            red(9, 4, Kind.KING)
            red(1, 4, Kind.HORSE)
            red(1, 3, Kind.PAWN)
            red(1, 5, Kind.PAWN)
            red(7, 1, Kind.CANNON)
            black(0, 4, Kind.KING)
        },
        steps = listOf(
            LessonStep(
                goal = LessonGoal.EXACT,
                moves = intArrayOf(mv(7, 1, 7, 4)),
                tip = "马顶在将门口，炮在后面隔着自己的马照将，将左右都被兵堵死——这就是马后炮。",
                wrong = "把炮平到跟对方将、你的马在同一条竖线上。炮要隔着马才能打到将。"
            )
        ),
        outro = "认住这个形状：将门口有你的马，马后面一架炮，将就无路可走。"
    )

    /** 第 4 课：一车封一边、另一车照将，一步将死 */
    private fun mateRook() = Lesson(
        title = "双车配合 · 一步杀",
        subtitle = "一车封路，一车照将",
        intro = "上面那台车封住将的左边，兵堵住右边，只差正面一刀。",
        cells = pos {
            red(9, 3, Kind.KING)
            red(2, 3, Kind.ROOK)
            red(5, 2, Kind.ROOK)
            red(1, 5, Kind.PAWN)
            black(0, 4, Kind.KING)
        },
        steps = listOf(
            LessonStep(
                goal = LessonGoal.EXACT,
                moves = intArrayOf(mv(5, 2, 5, 4)),
                tip = "车开到跟黑将同一条竖线上照将：左右被车和兵堵死，将没地方躲。",
                wrong = "把下面这台车开到跟黑将同一条竖线上。将的左右已经被车和兵堵住了。"
            )
        ),
        outro = "双车最好配合：一台管一条线，把将的活动范围越压越小。"
    )

    /** 第 5 课：白送的子先吃 */
    private fun freePiece() = Lesson(
        title = "白送的子先吃",
        subtitle = "没人保护的子就是白送的",
        intro = "黑马孤零零摆在你的车口上，后面没人保护。",
        cells = pos {
            red(9, 4, Kind.KING)
            red(5, 4, Kind.ROOK)
            black(0, 3, Kind.KING)
            black(2, 4, Kind.HORSE)
        },
        steps = listOf(
            LessonStep(
                goal = LessonGoal.EXACT,
                moves = intArrayOf(mv(5, 4, 2, 4)),
                tip = "对，白送的子先吃。吃之前看一眼：这个子后面有没有人保护。",
                wrong = "黑马就在你的车口上，而且后面没有子保护它——直接吃。"
            )
        ),
        outro = "每步先找一遍：对方有没有子正好落在你的车、炮、马口上，而且没人保护。"
    )
}
