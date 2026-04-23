package ca.islandhealth.cldscoringv2.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cld.v2")
public class V2ScoringProperties {
    private int targetGoalElements = 10;
    private boolean requirePatientIdentity = true;
    private String mrnPattern;
    private String phnPattern;
    private int valueWindowLines = 1;

    public int getTargetGoalElements() { return targetGoalElements; }
    public void setTargetGoalElements(int targetGoalElements) { this.targetGoalElements = targetGoalElements; }

    public boolean isRequirePatientIdentity() { return requirePatientIdentity; }
    public void setRequirePatientIdentity(boolean requirePatientIdentity) { this.requirePatientIdentity = requirePatientIdentity; }

    public String getMrnPattern() { return mrnPattern; }
    public void setMrnPattern(String mrnPattern) { this.mrnPattern = mrnPattern; }

    public String getPhnPattern() { return phnPattern; }
    public void setPhnPattern(String phnPattern) { this.phnPattern = phnPattern; }

    public int getValueWindowLines() { return valueWindowLines; }
    public void setValueWindowLines(int valueWindowLines) { this.valueWindowLines = valueWindowLines; }
}
