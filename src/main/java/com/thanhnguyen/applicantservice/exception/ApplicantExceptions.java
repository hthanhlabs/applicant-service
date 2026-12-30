package com.thanhnguyen.applicantservice.exception;

public class ApplicantExceptions {

    private ApplicantExceptions() {
    }

    public static class ApplicantNotFoundException extends RuntimeException {
        public ApplicantNotFoundException(String message) {
            super(message);
        }
    }

    public static class DuplicateNationalIdException extends RuntimeException {
        public DuplicateNationalIdException(String message) {
            super(message);
        }
    }

    public static class AlreadyHasProfileException extends RuntimeException {
        public AlreadyHasProfileException(String message) {
            super(message);
        }
    }

    public static class AccessDeniedException extends RuntimeException {
        public AccessDeniedException(String message) {
            super(message);
        }
    }
}
