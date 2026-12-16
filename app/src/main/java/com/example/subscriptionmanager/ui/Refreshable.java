package com.example.subscriptionmanager.ui;

/**
 * Fragment 数据刷新接口，由 MainActivity 在数据变化或返回前台时调用。
 */
public interface Refreshable {
    void refresh();
}
