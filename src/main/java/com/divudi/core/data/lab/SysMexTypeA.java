package com.divudi.core.data.lab;

import com.divudi.core.util.ResultNumber;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Deprecated
public class SysMexTypeA {

    int startNum = 1;
    private String inputString;
    private int lengthOfMessage = 253;
    private int sampleIdStart = startNum + 30;
    private int sampleIdEnd = sampleIdStart + 15;
    private int wbcStart = sampleIdEnd;
    private int wbcEnd = wbcStart + 6;
    private int rbcStart = wbcEnd;
    private int rbcEnd = rbcStart + 5;
    private int hgbStart = rbcEnd;
    private int hgbEnd = hgbStart + 5;
    private int hctStart = hgbEnd;
    private int hctEnd = hctStart + 5;
    private int mcvStart = hctEnd;
    private int mcvEnd = mcvStart + 5;
    private int mchStart = mcvEnd;
    private int mchEnd = mchStart + 5;
    private int mchcStart = mchEnd;
    private int mchcEnd = mchcStart + 5;
    private int pltStart = mchcEnd;
    private int pltEnd = pltStart + 5;
    private int lymphPercentStart = pltEnd;
    private int lymphPercentEnd = lymphPercentStart + 5;
    private int monoPercentStart = lymphPercentEnd;
    private int monoPercentEnd = monoPercentStart + 5;
    private int neutPercentStart = monoPercentEnd;
    private int neutPercentEnd = neutPercentStart + 5;
    private int eoPercentStart = neutPercentEnd;
    private int eoPercentEnd = eoPercentStart + 5;
    private int basoPercentStart = eoPercentEnd;
    private int basoPercentEnd = basoPercentStart + 5;

    double wbcDiv = 1000;
    double rbcDiv = 1000;
    double hgbDiv = 100;
    double hctDiv = 100;
    double mcvDiv = 100;
    double mchDiv = 100;
    double mchcDiv = 100;
    double pltDiv = 0.01;
    double lymphPercentageDiv = 100;
    double monoPercentageDiv = 100;
    double neutPercentageDiv = 100;
    double eoPercentageDiv = 100;
    double basoPercentageDiv = 100;

    private long sampleId;
    private double wbc;
    private double rbc;
    private double hgb;
    private double hct;
    private double mcv;
    private double mch;
    private double mchc;
    private double plt;
    private double lymphPercentage;
    private double monoPercentage;
    private double neutPercentage;
    private double eoPercentage;
    private double basoPercentage;

    // Test codes of the fields that are blank in the message
    private final Set<String> blankFields = new HashSet<>();
    // Test code to the text of a field that is not a number
    private final Map<String, String> textFields = new HashMap<>();

    /**
     * True when the field of this test code is blank in the message. Its value
     * is then 0.0, but it is not a result.
     */
    public boolean isBlank(String testCode) {
        return blankFields.contains(testCode);
    }

    /**
     * The text of the field of this test code when it is not a number, else
     * null. The value of the field is then 0.0, but it is not a result.
     */
    public String textOf(String testCode) {
        return textFields.get(testCode);
    }

    private double read(String testCode, int start, int end, double div) {
        String text = inputString.substring(start, end);
        if (text.trim().isEmpty()) {
            blankFields.add(testCode);
            return 0.0;
        }
        Double number = ResultNumber.parseOrNull(text);
        if (number == null) {
            // Only this field has no number: the other fields keep their values
            textFields.put(testCode, text.trim());
            return 0.0;
        }
        return number / div;
    }

    public void populateValuesFromInputString() {
        blankFields.clear();
        textFields.clear();

        try {
            String sampleIdString = inputString.substring(sampleIdStart, sampleIdEnd).trim();
            sampleId = Long.parseLong(sampleIdString.replaceAll("\\s+", ""));


            wbc = read("WBC", wbcStart, wbcEnd, wbcDiv);

            rbc = read("RBC", rbcStart, rbcEnd, rbcDiv);

            hgb = read("HGB", hgbStart, hgbEnd, hgbDiv);

            hct = read("HCT", hctStart, hctEnd, hctDiv);

            mcv = read("MCV", mcvStart, mcvEnd, mcvDiv);

            mch = read("MCH", mchStart, mchEnd, mchDiv);

            mchc = read("MCHC", mchcStart, mchcEnd, mchcDiv);

            plt = read("PLT", pltStart, pltEnd, pltDiv);

            lymphPercentage = read("LYMPH%", lymphPercentStart, lymphPercentEnd, lymphPercentageDiv);

            monoPercentage = read("MONO%", monoPercentStart, monoPercentEnd, monoPercentageDiv);

            neutPercentage = read("NEUT%", neutPercentStart, neutPercentEnd, neutPercentageDiv);

            eoPercentage = read("EO%", eoPercentStart, eoPercentEnd, eoPercentageDiv);

            basoPercentage = read("BASO%", basoPercentStart, basoPercentEnd, basoPercentageDiv);

        } catch (NumberFormatException e) {
            // The sample number is not a number
            wbc = 0.0;
            rbc = 0.0;
            hgb = 0.0;
            hct = 0.0;
            mcv = 0.0;
            mch = 0.0;
            mchc = 0.0;
            plt = 0.0;
            lymphPercentage = 0.0;
            monoPercentage = 0.0;
            neutPercentage = 0.0;
            eoPercentage = 0.0;
            basoPercentage = 0.0;
        }

    }

    public boolean isCorrectReport() {
        return (wbc != 0.0 && rbc != 0.0 && hgb != 0.0 && hct != 0.0 && mcv != 0.0 && mch != 0.0 && mchc != 0.0
                && plt != 0.0 && lymphPercentage != 0.0 && monoPercentage != 0.0 && neutPercentage != 0.0
                && eoPercentage != 0.0 && basoPercentage != 0.0);
    }

    public String getInputString() {
        return inputString;
    }

    public void setInputString(String inputString) {
        this.inputString = inputString;
        populateValuesFromInputString();
    }

    public int getLengthOfMessage() {
        return lengthOfMessage;
    }

    public void setLengthOfMessage(int lengthOfMessage) {
        this.lengthOfMessage = lengthOfMessage;
    }

    public int getSampleIdStart() {
        return sampleIdStart;
    }

    public void setSampleIdStart(int sampleIdStart) {
        this.sampleIdStart = sampleIdStart;
    }

    public int getSampleIdEnd() {
        return sampleIdEnd;
    }

    public void setSampleIdEnd(int sampleIdEnd) {
        this.sampleIdEnd = sampleIdEnd;
    }

    public int getWbcStart() {
        return wbcStart;
    }

    public void setWbcStart(int wbcStart) {
        this.wbcStart = wbcStart;
    }

    public int getWbcEnd() {
        return wbcEnd;
    }

    public void setWbcEnd(int wbcEnd) {
        this.wbcEnd = wbcEnd;
    }

    public int getRbcStart() {
        return rbcStart;
    }

    public void setRbcStart(int rbcStart) {
        this.rbcStart = rbcStart;
    }

    public int getRbcEnd() {
        return rbcEnd;
    }

    public void setRbcEnd(int rbcEnd) {
        this.rbcEnd = rbcEnd;
    }

    public int getHgbStart() {
        return hgbStart;
    }

    public void setHgbStart(int hgbStart) {
        this.hgbStart = hgbStart;
    }

    public int getHgbEnd() {
        return hgbEnd;
    }

    public void setHgbEnd(int hgbEnd) {
        this.hgbEnd = hgbEnd;
    }

    public int getHctStart() {
        return hctStart;
    }

    public void setHctStart(int hctStart) {
        this.hctStart = hctStart;
    }

    public int getHctEnd() {
        return hctEnd;
    }

    public void setHctEnd(int hctEnd) {
        this.hctEnd = hctEnd;
    }

    public int getMcvStart() {
        return mcvStart;
    }

    public void setMcvStart(int mcvStart) {
        this.mcvStart = mcvStart;
    }

    public int getMcvEnd() {
        return mcvEnd;
    }

    public void setMcvEnd(int mcvEnd) {
        this.mcvEnd = mcvEnd;
    }

    public int getMchStart() {
        return mchStart;
    }

    public void setMchStart(int mchStart) {
        this.mchStart = mchStart;
    }

    public int getMchEnd() {
        return mchEnd;
    }

    public void setMchEnd(int mchEnd) {
        this.mchEnd = mchEnd;
    }

    public int getMchcStart() {
        return mchcStart;
    }

    public void setMchcStart(int mchcStart) {
        this.mchcStart = mchcStart;
    }

    public int getMchcEnd() {
        return mchcEnd;
    }

    public void setMchcEnd(int mchcEnd) {
        this.mchcEnd = mchcEnd;
    }

    public int getPltStart() {
        return pltStart;
    }

    public void setPltStart(int pltStart) {
        this.pltStart = pltStart;
    }

    public int getPltEnd() {
        return pltEnd;
    }

    public void setPltEnd(int pltEnd) {
        this.pltEnd = pltEnd;
    }

    public int getLymphPercentStart() {
        return lymphPercentStart;
    }

    public void setLymphPercentStart(int lymphPercentStart) {
        this.lymphPercentStart = lymphPercentStart;
    }

    public int getLymphPercentEnd() {
        return lymphPercentEnd;
    }

    public void setLymphPercentEnd(int lymphPercentEnd) {
        this.lymphPercentEnd = lymphPercentEnd;
    }

    public int getMonoPercentStart() {
        return monoPercentStart;
    }

    public void setMonoPercentStart(int monoPercentStart) {
        this.monoPercentStart = monoPercentStart;
    }

    public int getMonoPercentEnd() {
        return monoPercentEnd;
    }

    public void setMonoPercentEnd(int monoPercentEnd) {
        this.monoPercentEnd = monoPercentEnd;
    }

    public int getNeutPercentStart() {
        return neutPercentStart;
    }

    public void setNeutPercentStart(int neutPercentStart) {
        this.neutPercentStart = neutPercentStart;
    }

    public int getNeutPercentEnd() {
        return neutPercentEnd;
    }

    public void setNeutPercentEnd(int neutPercentEnd) {
        this.neutPercentEnd = neutPercentEnd;
    }

    public int getEoPercentStart() {
        return eoPercentStart;
    }

    public void setEoPercentStart(int eoPercentStart) {
        this.eoPercentStart = eoPercentStart;
    }

    public int getEoPercentEnd() {
        return eoPercentEnd;
    }

    public void setEoPercentEnd(int eoPercentEnd) {
        this.eoPercentEnd = eoPercentEnd;
    }

    public int getBasoPercentStart() {
        return basoPercentStart;
    }

    public void setBasoPercentStart(int basoPercentStart) {
        this.basoPercentStart = basoPercentStart;
    }

    public int getBasoPercentEnd() {
        return basoPercentEnd;
    }

    public void setBasoPercentEnd(int basoPercentEnd) {
        this.basoPercentEnd = basoPercentEnd;
    }

    public long getSampleId() {
        return sampleId;
    }

    public void setSampleId(long sampleId) {
        this.sampleId = sampleId;
    }

    public double getWbc() {
        return wbc;
    }

    public void setWbc(double wbc) {
        this.wbc = wbc;
    }

    public double getRbc() {
        return rbc;
    }

    public void setRbc(double rbc) {
        this.rbc = rbc;
    }

    public double getHgb() {
        return hgb;
    }

    public void setHgb(double hgb) {
        this.hgb = hgb;
    }

    public double getHct() {
        return hct;
    }

    public void setHct(double hct) {
        this.hct = hct;
    }

    public double getMcv() {
        return mcv;
    }

    public void setMcv(double mcv) {
        this.mcv = mcv;
    }

    public double getMch() {
        return mch;
    }

    public void setMch(double mch) {
        this.mch = mch;
    }

    public double getMchc() {
        return mchc;
    }

    public void setMchc(double mchc) {
        this.mchc = mchc;
    }

    public double getPlt() {
        return plt;
    }

    public void setPlt(double plt) {
        this.plt = plt;
    }

    public double getLymphPercentage() {
        return lymphPercentage;
    }

    public void setLymphPercentage(double lymphPercentage) {
        this.lymphPercentage = lymphPercentage;
    }

    public double getMonoPercentage() {
        return monoPercentage;
    }

    public void setMonoPercentage(double monoPercentage) {
        this.monoPercentage = monoPercentage;
    }

    public double getNeutPercentage() {
        return neutPercentage;
    }

    public void setNeutPercentage(double neutPercentage) {
        this.neutPercentage = neutPercentage;
    }

    public double getEoPercentage() {
        return eoPercentage;
    }

    public void setEoPercentage(double eoPercentage) {
        this.eoPercentage = eoPercentage;
    }

    public double getBasoPercentage() {
        return basoPercentage;
    }

    public void setBasoPercentage(double basoPercentage) {
        this.basoPercentage = basoPercentage;
    }

}
