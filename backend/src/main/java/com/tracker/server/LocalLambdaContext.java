package com.tracker.server;

import com.amazonaws.services.lambda.runtime.ClientContext;
import com.amazonaws.services.lambda.runtime.CognitoIdentity;
import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.LambdaLogger;

/**
 * Minimal {@link Context} implementation used when running the Lambda handler locally.
 */
public class LocalLambdaContext implements Context {

    private final String requestId;
    private final LambdaLogger logger = new LambdaLogger() {
        @Override
        public void log(String message) {
            System.out.println("[LAMBDA] " + message);
        }

        @Override
        public void log(byte[] message) {
            System.out.println("[LAMBDA] " + new String(message));
        }
    };

    public LocalLambdaContext(String requestId) {
        this.requestId = requestId;
    }

    @Override
    public String getAwsRequestId() {
        return requestId;
    }

    @Override
    public String getLogGroupName() {
        return "local-log-group";
    }

    @Override
    public String getLogStreamName() {
        return "local-log-stream";
    }

    @Override
    public String getFunctionName() {
        return "ProductionEntryHandler";
    }

    @Override
    public String getFunctionVersion() {
        return "1";
    }

    @Override
    public String getInvokedFunctionArn() {
        return "arn:aws:lambda:us-east-1:000000000000:function:ProductionEntryHandler";
    }

    @Override
    public CognitoIdentity getIdentity() {
        return null;
    }

    @Override
    public ClientContext getClientContext() {
        return null;
    }

    @Override
    public int getRemainingTimeInMillis() {
        return 30000;
    }

    @Override
    public int getMemoryLimitInMB() {
        return 512;
    }

    @Override
    public LambdaLogger getLogger() {
        return logger;
    }
}
