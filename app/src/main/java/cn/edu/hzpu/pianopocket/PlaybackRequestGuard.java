package cn.edu.hzpu.pianopocket;

/**
 * 回放请求的“票据”管理：每次发起回放领取一张新票据，取消（停止、切后台、改速度）
 * 时把票据作废。异步读盘完成回来时只有票据仍有效才允许起音，避免切后台后补播。
 */
final class PlaybackRequestGuard {

    private int current;

    /** 领取新票据，之前的票据随即作废。 */
    int begin() {
        return ++current;
    }

    /** 作废所有在途票据。 */
    void invalidate() {
        current++;
    }

    /** 判断读到的事件是否还属于当前这次请求。 */
    boolean isValid(int token) {
        return token == current;
    }
}
