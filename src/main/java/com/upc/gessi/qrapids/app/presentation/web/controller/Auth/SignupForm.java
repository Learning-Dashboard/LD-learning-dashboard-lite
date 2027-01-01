package com.upc.gessi.qrapids.app.presentation.web.controller.Auth;

/**
 * Fields accepted from the user creation form. It does not include the id or the admin flag, so
 * that the form cannot be used to overwrite a user or to get administrator access.
 */
public class SignupForm {

    private String username;
    private String email;
    private String password;
    private Long appuser_question;
    private String question;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    /** Id of the security question. */
    public Long getAppuser_question() {
        return appuser_question;
    }

    public void setAppuser_question(Long appuser_question) {
        this.appuser_question = appuser_question;
    }

    /** Answer to the security question. */
    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }
}
