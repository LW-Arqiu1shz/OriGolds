package cn.arqiuowo.origolds;

/**
 * 弩射烟花的爆炸特效：火花消散速度为普通烟花的 {@value #SPEED} 倍，免得挡视野。
 *
 * <p>服务端爆炸时广播 {@link #EXPLODE_EVENT} 而不是原版的 17；客户端 mixin 收到后照常播放爆炸，
 * 只是这一次生成的火花（含拖尾火花）寿命除以 {@value #SPEED}。下面两个开关只在客户端线程上用。</p>
 */
public final class FireworkFade {
    public static final byte EXPLODE_EVENT = 117;
    public static final int SPEED = 4;
    /** 正在为弩射烟花生成爆炸（Starter 构造时读取）。 */
    public static boolean creating;
    /** 正在更新一个快速消散的 Starter 或火花（火花构造时读取）。 */
    public static boolean ticking;

    private FireworkFade() {
    }
}
