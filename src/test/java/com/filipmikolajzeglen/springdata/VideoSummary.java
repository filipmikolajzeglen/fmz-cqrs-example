package com.filipmikolajzeglen.springdata;

/** Record projection. Spring Data selects the two constructor arguments. */
public record VideoSummary(String title, int duration)
{
}
