package com.youran.mewiorbit;
interface IOrbitShell {
    String exec(String cmd) = 1;
    void destroy() = 16777114;
}
