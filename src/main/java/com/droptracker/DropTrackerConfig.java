package com.droptracker;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup("Drop Tracker")
public interface DropTrackerConfig extends Config
{
	@ConfigItem(
		keyName = "submitDrops",
		name = "Submit drops",
		description = "Upload received drops and your account name to the drop tracker server",
		warning = "This feature submits your IP address to a 3rd-party server not controlled or verified by RuneLite developers"
	)
	default boolean submitDrops()
	{
		return false;
	}
}
