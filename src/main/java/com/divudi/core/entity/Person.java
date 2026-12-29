/*
 * Author : Dr. M H B Ariyaratne
 *
 * Acting Consultant (Health Informatics), Department of Health Services, Southern Province
 * (94) 71 5812399
 * Email : buddhika.ari@gmail.com
 */
package com.divudi.core.entity;

import com.divudi.core.data.Sex;
import com.divudi.core.data.Title;
import com.divudi.core.entity.membership.MembershipScheme;
import java.io.Serializable;
import java.util.Calendar;
import java.util.Date;
import javax.annotation.PostConstruct;
import javax.persistence.CascadeType;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.ManyToOne;
import javax.persistence.OneToOne;
import javax.persistence.Temporal;
import javax.persistence.Transient;
import org.apache.commons.lang3.StringUtils;
import org.joda.time.LocalDate;
import org.joda.time.Period;
import org.joda.time.PeriodType;

/**
 *
 * Author : Dr. M H B Ariyaratne, MBBS, MSc, MD(Health Informatics) Acting
 * Consultant (Health Informatics)
 */
@Entity
public class Person implements Serializable, RetirableEntity  {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    static final long serialVersionUID = 1L;

    String name;
    String description;
    String nic;
    String address;
    String fax;
    String email;
    String website;
    String mobile;
    String phone;
    @Column(name = "TNAME")
    String fullName;
    @Column(name = "SNAME")
    String nameWithInitials;

    String initials;
    String surName;
    String lastName;
    String zoneCode;

    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date dob;

    @OneToOne(mappedBy = "webUserPerson", cascade = CascadeType.ALL)
    private WebUser webUser;

    @Transient
    boolean ageCalculated = false;

    // Created Properties
    @ManyToOne
    WebUser creater;

    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date createdAt;
    @ManyToOne
    WebUser editer;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date editedAt;

    // Retiring properties
    boolean retired;
    @ManyToOne
    WebUser retirer;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    Date retiredAt;
    String retireComments;
    @ManyToOne
    Area area;
    @ManyToOne
    Institution institution;
    @ManyToOne
    Department department;
    @Enumerated(EnumType.STRING)
    Title title;
    @Enumerated(EnumType.STRING)
    Sex sex;
    @Transient
    String nameWithTitle;
    boolean foreigner = false;

    @ManyToOne
    Item civilStatus;
    @ManyToOne
    Item race;
    @ManyToOne
    Item bloodGroup;
    @ManyToOne
    Item occupation;
    @ManyToOne
    private Item religion;

    @ManyToOne
    private MembershipScheme membershipScheme;

    // The highest age in each box: 150 years
    private static final int MAX_AGE_YEARS = 150;
    private static final int MAX_AGE_MONTHS = 150 * 12;
    private static final int MAX_AGE_DAYS = 150 * 366;

    @Transient
    int ageMonthsComponent;
    @Transient
    int ageDaysComponent;
    @Transient
    int ageYearsComponent;
    // The three components are the typed age, not the age worked out from the date of birth
    @Transient
    private boolean ageTyped;
    // Date of birth before the age was typed, null when there was none
    @Transient
    private Date dobBeforeTypedAge;
    @Transient
    String ageAsString;
    @Transient
    private String ageAsShortString;
    @Transient
    long ageInDays;
    @Transient
    int serealNumber;
    @Transient
    private String smsNumber;

    // @Inject
    // SessionController SessionController;
    @PostConstruct
    public void init() {
        calAgeFromDob();
    }

    public Item getCivilStatus() {
        return civilStatus;
    }

    public void setCivilStatus(Item civilStatus) {
        this.civilStatus = civilStatus;
    }

    public Item getRace() {
        return race;
    }

    public void setRace(Item race) {
        this.race = race;
    }

    public Item getBloodGroup() {
        return bloodGroup;
    }

    public void setBloodGroup(Item bloodGroup) {
        this.bloodGroup = bloodGroup;
    }

    public Item getOccupation() {
        return occupation;
    }

    public void setOccupation(Item occupation) {
        this.occupation = occupation;
    }

    public boolean isForeigner() {
        return foreigner;
    }

    public void setForeigner(boolean foreigner) {
        this.foreigner = foreigner;
    }

    public void calAgeFromDob() {
        ageAsString = "";
        ageInDays = 0L;
        if (getDob() == null) {
            return;
        }

        LocalDate ldDob = new LocalDate(getDob());
        LocalDate currentDate = LocalDate.now();

        Period period = new Period(ldDob, currentDate, PeriodType.yearMonthDay());

        int years = period.getYears();
        int months = period.getMonths();
        int days = period.getDays();

        if (years > 12) {
            ageAsString = years + " Years";
        } else if (years > 0) {
            ageAsString = years + " Years and " + months + " Months";
        } else {
            ageAsString = months + " Months and " + days + " Days";
        }

        period = new Period(ldDob, currentDate, PeriodType.days());
        ageInDays = (long) period.getDays();
        fillAgeComponentsFromDob();
    }

    public void calShortAgeFromDob() {
        ageAsShortString = "";
        ageInDays = 0L;
        if (getDob() == null) {
            return;
        }

        LocalDate ldDob = new LocalDate(getDob());
        LocalDate currentDate = LocalDate.now();

        Period period = new Period(ldDob, currentDate, PeriodType.yearMonthDay());

        int years = period.getYears();
        int months = period.getMonths();
        int days = period.getDays();

        if (years > 5) {
            ageAsShortString = years + " Y ";
        } else if (years > 0) {
            ageAsShortString = years + " Y " + " " + months + " M ";
        } else if (months > 0) {
            ageAsShortString = months + " M " + " " + days + " D ";
        } else {
            ageAsShortString = days + " D ";
        }

        period = new Period(ldDob, currentDate, PeriodType.days());
        ageInDays = (long) period.getDays();
        fillAgeComponentsFromDob();
    }

    /**
     * Works out the date of birth from the typed age when there is no date yet.
     * The age setters keep an existing date in step, so it is left alone here:
     * pages also call this after an age field was left unchanged.
     */
    public void calDobFromAge() {
        if (dob != null || !hasAgeComponents()) {
            return;
        }
        this.dob = dobOfAgeComponents().toDate();
    }

    /**
     * Restores the date of birth from the entered age when the form submitted an
     * empty date of birth. On a full-form submit the date-of-birth input is
     * applied after the Years/Months/Days inputs, so if it was still empty (the
     * age field's ajax had not re-rendered it yet) it clears the date the age
     * setters had just calculated, while the age components keep their values (#24928).
     */
    public void fillDobFromAgeComponentsIfMissing() {
        if (dob != null) {
            return;
        }
        calDobFromAge();
    }

    public String getAgeAsString() {
        calAgeFromDob();
        if (ageAsString == null || ageAsString.trim().equals("")) {
            ageAsString = "Not Recorded";
        }
        return ageAsString;
    }

    public String getAgeAsShortString() {
        calShortAgeFromDob();
        if (ageAsShortString == null || ageAsShortString.trim().equals("")) {
            ageAsShortString = "";
        }
        return ageAsShortString;
    }

    public Long getAgeInDays() {
        return ageInDays;
    }

    public Integer getAgeMonthsComponent() {
        calAgeFromDob();
        return ageMonthsComponent;
    }

    public Integer getAgeDaysComponent() {
        calAgeFromDob();
        return ageDaysComponent;
    }

    public Integer getAgeYearsComponent() {
        calAgeFromDob();
        return ageYearsComponent;
    }

    // Age setters: null is an emptied box, and a number out of range is a typing
    // error (a phone number in the wrong box). Both mean no entry, so the value from
    // before the typing comes back, and a stored date of birth stays.
    public void setAgeMonthsComponent(Integer ageMonthsComponent) {
        fillAgeComponentsFromDob();
        int entered = usableAge(ageMonthsComponent, MAX_AGE_MONTHS, ageBeforeTyping().getMonths());
        if (dob != null && entered == this.ageMonthsComponent) {
            return;
        }
        startTypedAge();
        this.ageMonthsComponent = entered;
        changeDobToTypedAge();
    }

    public void setAgeDaysComponent(Integer ageDaysComponent) {
        fillAgeComponentsFromDob();
        int entered = usableAge(ageDaysComponent, MAX_AGE_DAYS, ageBeforeTyping().getDays());
        if (dob != null && entered == this.ageDaysComponent) {
            return;
        }
        startTypedAge();
        this.ageDaysComponent = entered;
        changeDobToTypedAge();
    }

    public void setAgeYearsComponent(Integer ageYearsComponent) {
        fillAgeComponentsFromDob();
        int entered = usableAge(ageYearsComponent, MAX_AGE_YEARS, ageBeforeTyping().getYears());
        if (dob != null && entered == this.ageYearsComponent) {
            return;
        }
        startTypedAge();
        this.ageYearsComponent = entered;
        changeDobToTypedAge();
    }

    private static int usableAge(Integer typed, int max, int beforeTyping) {
        return typed == null || typed < 0 || typed > max ? beforeTyping : typed;
    }

    /**
     * Makes the components the age of the date of birth. A typed age that still
     * gives this date stays as it was typed (14 months does not become 1 year
     * and 2 months), because the form does not draw the other age boxes again.
     */
    private void fillAgeComponentsFromDob() {
        if (dob == null || (ageTyped && dobOfAgeComponents().equals(new LocalDate(dob)))) {
            return;
        }
        Period age = ageOf(dob);
        ageYearsComponent = age.getYears();
        ageMonthsComponent = age.getMonths();
        ageDaysComponent = age.getDays();
        ageTyped = false;
    }

    /**
     * The date of birth is saved. An age box that is emptied later must bring
     * back this date, not the date from before the save.
     */
    public void endTypedAge() {
        ageTyped = false;
    }

    private void startTypedAge() {
        if (!ageTyped) {
            dobBeforeTypedAge = dob;
            ageTyped = true;
        }
    }

    private void changeDobToTypedAge() {
        Period before = ageBeforeTyping();
        if (ageYearsComponent == before.getYears() && ageMonthsComponent == before.getMonths()
                && ageDaysComponent == before.getDays()) {
            // Birth date to age to birth date does not always give the same date
            dob = dobBeforeTypedAge;
            ageTyped = false;
            return;
        }
        dob = dobOfAgeComponents().toDate();
    }

    private Period ageBeforeTyping() {
        Date before = ageTyped ? dobBeforeTypedAge : dob;
        return before == null ? new Period(0, PeriodType.yearMonthDay()) : ageOf(before);
    }

    private boolean hasAgeComponents() {
        return ageYearsComponent > 0 || ageMonthsComponent > 0 || ageDaysComponent > 0;
    }

    private LocalDate dobOfAgeComponents() {
        return LocalDate.now().minusYears(ageYearsComponent).minusMonths(ageMonthsComponent).minusDays(ageDaysComponent);
    }

    private static Period ageOf(Date birthDate) {
        return new Period(new LocalDate(birthDate), LocalDate.now(), PeriodType.yearMonthDay());
    }

    public String getNameWithTitle() {
        // Title labels already end with a space ("Mr. "), so trim both parts
        // and join with exactly one space to avoid "Mr.  Name".
        String temT = getTitle() == null ? "" : getTitle().getLabel().trim();
        String temN = getName() == null ? "" : getName().trim();
        if (temT.isEmpty()) {
            nameWithTitle = temN;
        } else if (temN.isEmpty()) {
            nameWithTitle = temT;
        } else {
            nameWithTitle = temT + " " + temN;
        }
        return nameWithTitle;
    }
    
    public String getCapitalNameWithTitle() {
        nameWithTitle = getNameWithTitle();
        return nameWithTitle.toUpperCase();
    }
    
    public String getCapitalName() {
        name = getName();
        return name.toUpperCase();
    }
    
    public static Boolean checkAgeSex(Date dob, Sex sex, Title title) {
        Date toDate = Calendar.getInstance().getTime();

        if ((toDate.getTime() - dob.getTime()) / (1000 * 60 * 60 * 24) == 0) {
            return false;
        }

        long age = ((toDate.getTime() - dob.getTime()) / (1000 * 60 * 60 * 24)) / 365;

        if (title == Title.Baby || title == Title.Baby_Of) {
            if (age > 6) {
                return false;
            }
        } else if ((title == Title.Master)) {
            if (age > 13) {
                return false;
            }
        }

        if (title == Title.Mrs || title == Title.Ms || title == Title.Miss || title == Title.DrMrs || title == Title.DrMiss) {
            return sex != Sex.Male;
        }

        if (title == Title.Mr || title == Title.Master || title == Title.Dr) {
            return sex != Sex.Female;
        }

        return true;
    }

    public void setNameWithTitle(String nameWithTitle) {
        this.nameWithTitle = nameWithTitle.toUpperCase();
    }

    public Sex getSex() {
        return sex;
    }

    public void setSex(Sex sex) {
        this.sex = sex;
    }

    @Override
    public String getRetireComments() {
        return retireComments;
    }

    @Override
    public void setRetireComments(String retireComments) {
        this.retireComments = retireComments;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Date getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }

    // public WebUser getEditer() {
    // return editer;
    // }
    //
    // public void setEditer(WebUser editer) {
    // this.editer = editer;
    // }
    //
    // public Date getEditedAt() {
    // return editedAt;
    // }
    //
    // public void setEditedAt(Date editedAt) {
    // this.editedAt = editedAt;
    // }
    public WebUser getCreater() {
        return creater;
    }

    public void setCreater(WebUser creater) {
        this.creater = creater;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getInitials() {
        return initials;
    }

    public void setInitials(String initials) {
        this.initials = initials;
    }

    public String getSurName() {
        return surName;
    }

    public void setSurName(String surName) {
        this.surName = surName;
    }

    public String getZoneCode() {
        return zoneCode;
    }

    public void setZoneCode(String zoneCode) {
        this.zoneCode = zoneCode;
    }

    @Override
    public boolean isRetired() {
        return retired;
    }

    @Override
    public void setRetired(boolean retired) {
        this.retired = retired;
    }

    @Override
    public Date getRetiredAt() {
        return retiredAt;
    }

    @Override
    public void setRetiredAt(Date retiredAt) {
        this.retiredAt = retiredAt;
    }

    @Override
    public WebUser getRetirer() {
        return retirer;
    }

    @Override
    public void setRetirer(WebUser retirer) {
        this.retirer = retirer;
    }

    @Transient
    public String getShortenedName() {
        if (name == null || name.trim().isEmpty()) {
            return "";
        }
        String[] words = name.trim().split("\\s+");
        StringBuilder shortenedName = new StringBuilder();

        for (String word : words) {
            if (word.length() > 6) {
                word = word.substring(0, 6);
            }
            shortenedName.append(capitalize(word)).append(" ");
        }

        return shortenedName.toString().trim();
    }

    private String capitalize(String word) {
        if (word == null || word.isEmpty()) {
            return word;
        }
        return word.substring(0, 1).toUpperCase() + word.substring(1).toLowerCase();
    }

    @Override
    public int hashCode() {
        int hash = 0;
        hash += (id != null ? id.hashCode() : 0);
        return hash;
    }

    @Override
    public boolean equals(Object object) {
        if (!(object instanceof Person)) {
            return false;
        }
        Person other = (Person) object;
        if ((this.id == null && other.id != null) || (this.id != null && !this.id.equals(other.id))) {
            return false;
        }
        return true;
    }

    @Override
    public String toString() {
        return name;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getFax() {
        return fax;
    }

    public void setFax(String fax) {
        this.fax = fax;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getWebsite() {
        return website;
    }

    public void setWebsite(String website) {
        this.website = website;
    }

    public String getMobile() {
        return mobile;
    }

    public void setMobile(String mobile) {
        this.mobile = mobile;
    }

    public Area getArea() {
        return area;
    }

    public void setArea(Area area) {
        this.area = area;
    }

    public Institution getInstitution() {
        return institution;
    }

    public void setInstitution(Institution institution) {
        this.institution = institution;
    }

    public Department getDepartment() {
        return department;
    }

    public void setDepartment(Department department) {
        this.department = department;
    }

    public Title getTitle() {
        return title;
    }

    public void setTitle(Title title) {
        this.title = title;
        if (title == null) {
            return;
        }
        switch (this.title) {
            case Dr:
            case Master:
            case Mr:
            case Prof:
                this.sex = Sex.Male;
                break;
            case DrMiss:
            case DrMrs:
            case DrMs:
            case Miss:
            case Mrs:
            case Ms:
            case ProfMrs:
                this.sex = Sex.Female;
                break;
            default:
        }

    }

    public Date getDob() {
        return dob;
    }

    public void setDob(Date dob) {
        this.dob = dob;
        calAgeFromDob();
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getNameWithInitials() {
        return nameWithInitials;
    }

    public void setNameWithInitials(String nameWithInitials) {
        this.nameWithInitials = nameWithInitials;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getNic() {
        return nic;
    }

    public void setNic(String nic) {
        this.nic = nic;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public MembershipScheme getMembershipScheme() {
        return membershipScheme;
    }

    public void setMembershipScheme(MembershipScheme membershipScheme) {
        this.membershipScheme = membershipScheme;
    }

    public int getSerealNumber() {
        return serealNumber;
    }

    public void setSerealNumber(int serealNumber) {
        this.serealNumber = serealNumber;
    }

    public WebUser getWebUser() {
        if (webUser == null) {
            webUser = new WebUser();
            webUser.setWebUserPerson(this);
        }
        return webUser;
    }

    public void setWebUser(WebUser webUser) {
        this.webUser = webUser;
    }

    public Item getReligion() {
        return religion;
    }

    public void setReligion(Item religion) {
        this.religion = religion;
    }

    public String getSmsNumber() {
        if (StringUtils.isNotBlank(mobile)) {
            return mobile;
        } else if (StringUtils.isNotBlank(phone)) {
            return phone;
        } else {
            return "";
        }
    }

    public void setSmsNumber(String smsNumber) {
        this.smsNumber = smsNumber;
    }
}
