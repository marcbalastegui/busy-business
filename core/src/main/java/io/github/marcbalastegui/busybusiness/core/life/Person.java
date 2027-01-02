package io.github.marcbalastegui.busybusiness.core.life;

import java.util.UUID;

/**
 * Who a villager is, apart from their economy (DESIGN.md 6): name, family and age. A child has no purse and no
 * trade: they are a Person only, until they grow up and become a villager too.
 */
public final class Person {
    private final UUID id;
    private final String given;
    private final String surname;
    final UUID parentA;
    final UUID parentB;
    UUID partner;
    /** Days left until they are grown up; 0 for an adult. */
    int childDays;
    /** Days lived as an adult, and how many they will live. Only days with the player around count. */
    int age;
    int lifespan;
    /** Days of hunger on their back: one more each day without food, one less each day they eat. */
    int hunger;
    /** Days in a row without hunger. */
    int calmDays;
    boolean ill;
    /** Days in bed at home until a wound is healed (a fire, a flood, an assault); 0 if there is none. */
    int wounded;
    /** What they have learnt, and the lessons they have on the way to the next level ({@link Education}). */
    Education.Level studies = Education.Level.NONE;
    int lessons;
    /** What they have put aside for an estate, in cents: apart from their purse. */
    long savings;

    Person(UUID id, String given, String surname, UUID parentA, UUID parentB, int childDays) {
        this.id = id;
        this.given = given;
        this.surname = surname;
        this.parentA = parentA;
        this.parentB = parentB;
        this.childDays = childDays;
    }

    public UUID id() { return id; }
    public String given() { return given; }
    public String surname() { return surname; }
    public String name() { return given + " " + surname; }
    public UUID partner() { return partner; }
    public UUID parentA() { return parentA; }
    public UUID parentB() { return parentB; }
    public boolean isChild() { return childDays > 0; }
    /** Days left until they are grown up; 0 for an adult. */
    public int childDaysLeft() { return childDays; }
    public boolean isIll() { return ill; }
    public boolean isWounded() { return wounded > 0; }
    /** Days of rest at home it still needs. */
    public int woundDays() { return wounded; }
    public Education.Level studies() { return studies; }
    public long savings() { return savings; }
    public int age() { return age; }
    /** Their last days: their hair goes grey. */
    public boolean isElder(int greyDays) { return !isChild() && lifespan - age <= greyDays; }
    public int hunger() { return hunger; }

    public boolean isChildOf(UUID other) { return other.equals(parentA) || other.equals(parentB); }

    /** Parent and child, or brothers and sisters. */
    boolean isCloseFamilyOf(Person o) {
        return isChildOf(o.id) || o.isChildOf(id)
                || parentA != null && o.isChildOf(parentA) || parentB != null && o.isChildOf(parentB);
    }
}
