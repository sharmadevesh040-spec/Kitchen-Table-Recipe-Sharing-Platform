package com.kitchentable.stats;

import com.kitchentable.activity.ActivityBroadcaster;
import com.kitchentable.activity.ActivityService;
import com.kitchentable.stats.AdminStatsModels.StatisticsChartData;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Controller
@RequestMapping("/admin")
public class AdminDashboardController {

    private final StatisticsService statisticsService;
    private final ActivityService activityService;
    private final ActivityBroadcaster activityBroadcaster;

    public AdminDashboardController(
            StatisticsService statisticsService,
            ActivityService activityService,
            ActivityBroadcaster activityBroadcaster
    ) {
        this.statisticsService = statisticsService;
        this.activityService = activityService;
        this.activityBroadcaster = activityBroadcaster;
    }

    @GetMapping
    public String overview(Model model) {
        model.addAttribute("activeNav", "overview");
        model.addAttribute("overview", statisticsService.loadOverview());
        return "admin/dashboard";
    }

    @GetMapping("/statistics")
    public String statisticsPage(Model model) {
        model.addAttribute("activeNav", "statistics");
        model.addAttribute("tables", statisticsService.loadTables());
        return "admin/statistics";
    }

    @GetMapping("/statistics/data")
    @ResponseBody
    public StatisticsChartData statisticsData() {
        return statisticsService.loadChartData();
    }

    @GetMapping("/activity")
    public String activityPage(Model model) {
        model.addAttribute("activeNav", "activity");
        model.addAttribute("events", activityService.recent());
        return "admin/activity";
    }

    @GetMapping(value = "/activity/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @ResponseBody
    public SseEmitter activityStream() {
        return activityBroadcaster.subscribe();
    }
}
