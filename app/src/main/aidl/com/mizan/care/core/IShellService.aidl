package com.mizan.care.core;

interface IShellService {
    void destroy() = 16777114;
    String exec(String command, int timeoutSeconds) = 1;
}
