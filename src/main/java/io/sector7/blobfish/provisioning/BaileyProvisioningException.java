package io.sector7.blobfish.provisioning;

public class BaileyProvisioningException extends RuntimeException {

    public BaileyProvisioningException(String message) {
        super(message);
    }

    public BaileyProvisioningException(String message, Throwable cause) {
        super(message, cause);
    }
}
