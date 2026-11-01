import 'package:flutter/material.dart';
import 'home_screen.dart';
import 'movies_screen.dart';
import 'series_screen.dart';

class MainNavScreen extends StatefulWidget {
  final String email;
  const MainNavScreen({super.key, required this.email});

  @override
  State<MainNavScreen> createState() => _MainNavScreenState();
}

class _MainNavScreenState extends State<MainNavScreen> {
  int _tab = 0;

  late final List<Widget> _screens;

  @override
  void initState() {
    super.initState();
    _screens = [
      HomeScreen(email: widget.email),
      const MoviesScreen(),
      const SeriesScreen(),
    ];
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFF0f0f13),
      body: IndexedStack(index: _tab, children: _screens),
      bottomNavigationBar: NavigationBar(
        selectedIndex: _tab,
        onDestinationSelected: (i) => setState(() => _tab = i),
        backgroundColor: const Color(0xFF1a1a22),
        indicatorColor: const Color(0xFF5A8AEF).withOpacity(0.20),
        labelBehavior: NavigationDestinationLabelBehavior.alwaysShow,
        destinations: const [
          NavigationDestination(
            icon: Icon(Icons.live_tv_outlined, color: Color(0xFF777788)),
            selectedIcon: Icon(Icons.live_tv, color: Color(0xFF5A8AEF)),
            label: 'Live TV',
          ),
          NavigationDestination(
            icon: Icon(Icons.movie_outlined, color: Color(0xFF777788)),
            selectedIcon: Icon(Icons.movie, color: Color(0xFF5A8AEF)),
            label: 'Movies',
          ),
          NavigationDestination(
            icon: Icon(Icons.tv_outlined, color: Color(0xFF777788)),
            selectedIcon: Icon(Icons.tv, color: Color(0xFF5A8AEF)),
            label: 'Series',
          ),
        ],
      ),
    );
  }
}
