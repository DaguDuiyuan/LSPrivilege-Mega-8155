package org.lsposed.lsprivilege.run;

import org.lsposed.lsprivilege.run.RunHostKrpcMessage;

/** One-way, business-agnostic endpoint carrying only official kRPC string/binary messages. */
oneway interface IRunHostKrpcEndpoint {
    void send(in RunHostKrpcMessage message) = 1;
    void closeTransport() = 2;
    void failTransport(int stableCode) = 3;
}
